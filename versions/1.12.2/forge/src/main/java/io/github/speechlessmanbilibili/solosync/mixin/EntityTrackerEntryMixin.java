/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.EntityArrowGroundAccessor;
import io.github.speechlessmanbilibili.solosync.core.EntitySyncLodPolicy;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityTracker;
import net.minecraft.entity.EntityTrackerEntry;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.passive.EntitySquid;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 1.12.2 服务端实体同步节流优化 Mixin。
 * 涵盖纯本地单人类型分流与超预算动态距离 LOD（平时常规生物全视距满频，掉落物/经验球与插地箭矢按类型分流）、
 * ticksSinceLastForcedTeleport 原版速率保护、近战击退跨刻跟进（MC-297196）、弹射物首刻同步与鱿鱼游动同步（MC-225422）。
 */
@Mixin(EntityTrackerEntry.class)
public abstract class EntityTrackerEntryMixin {

    /** 静止挂件等极低频实体的原版同步周期阈值（原版画与展示框为 Integer.MAX_VALUE） */
    private static final int STATIC_ENTITY_INTERVAL_THRESHOLD = 1000;

    @Shadow
    private long encodedPosX;

    @Shadow
    private long encodedPosY;

    @Shadow
    private long encodedPosZ;

    @Shadow
    @Final
    private Entity trackedEntity;

    @Shadow
    @Final
    private int updateFrequency;

    @Shadow
    public int updateCounter;

    @Shadow
    private int ticksSinceLastForcedTeleport;

    @Unique
    private int solosync$impulseFollowUpTicks = 0;

    /** 标记本刻是否由 SoloSync 缩短了同步周期 */
    @Unique
    private boolean solosync$boostedThisTick = false;

    /** 上一次允许推进 ticksSinceLastForcedTeleport 时的原版周期桶编号（updateCounter / updateFrequency） */
    @Unique
    private int solosync$lastTeleportBucket = -1;

    @Inject(method = "updatePlayerList", at = @At("HEAD"))
    private void solosync$trackKnockbackImpulse(List<?> players, CallbackInfo ci) {
        this.solosync$boostedThisTick = false;
        if (SoloSyncConfig.get().fixKnockbackSyncDelay && this.trackedEntity.velocityChanged) {
            this.solosync$impulseFollowUpTicks = 2;
        }
    }

    @Redirect(
            method = "updatePlayerList",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/entity/EntityTrackerEntry;updateFrequency:I",
                    opcode = Opcodes.GETFIELD
            )
    )
    private int solosync$adjustUpdateFrequency(EntityTrackerEntry instance) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (this.updateFrequency <= 0) {
            return this.updateFrequency;
        }
        int effectiveFrequency = this.updateFrequency;
        if (this.updateFrequency >= STATIC_ENTITY_INTERVAL_THRESHOLD) {
            // 修复 MC-44654：末地水晶、药水云等超长周期实体被传送或活塞推动时，仅在编码位移达到原版发送阈值（平方和 >= 128）时放行同步 1 次
            if (cfg.fixStaticEntityTeleportSync && this.updateCounter > 0) {
                long dx = EntityTracker.getPositionLong(this.trackedEntity.posX) - this.encodedPosX;
                long dy = EntityTracker.getPositionLong(this.trackedEntity.posY) - this.encodedPosY;
                long dz = EntityTracker.getPositionLong(this.trackedEntity.posZ) - this.encodedPosZ;
                if (Math.abs(dx) >= 12L || Math.abs(dy) >= 12L || Math.abs(dz) >= 12L
                        || (dx * dx + dy * dy + dz * dz) >= 128L) {
                    effectiveFrequency = 1;
                }
            }
        } else {
            MinecraftServer server = this.trackedEntity.world != null
                    ? this.trackedEntity.world.getMinecraftServer()
                    : null;
            if (cfg.syncEntityPositionsEveryTick
                    && server != null
                    && server.isSinglePlayer()
                    && !server.isDedicatedServer()
                    && TickLockstepController.getInstance().isSingleplayerSessionActive()) {
                TickLockstepController controller = TickLockstepController.getInstance();
                EntitySyncLodPolicy.EntitySyncCategory category = this.solosync$classifyEntity();
                double nearestDistSq = cfg.entitySyncLod ? this.solosync$nearestPlayerDistanceSqr() : 0.0;
                if (cfg.entitySyncLod
                        && this.updateFrequency > 1
                        && category == EntitySyncLodPolicy.EntitySyncCategory.NORMAL
                        && Double.isFinite(nearestDistSq)
                        && nearestDistSq <= EntitySyncLodPolicy.ACTIVE_COUNT_MAX_RANGE_SQ) {
                    controller.recordTrackedNormalEntity();
                }
                boolean backpressure = cfg.entitySyncLod && controller.isBackpressureActive();
                int activeCount = cfg.entitySyncLod ? controller.getLastTrackedNormalEntityCount() : 0;
                effectiveFrequency = EntitySyncLodPolicy.resolveServerInterval(
                        this.updateFrequency, cfg.entitySyncLod, category, nearestDistSq,
                        backpressure, activeCount, cfg.entitySyncLodDensityBudget
                );
            }
            if (cfg.fixKnockbackSyncDelay && this.solosync$impulseFollowUpTicks > 0) {
                effectiveFrequency = 1;
            } else if (cfg.fixEntitySpawnPhase && this.trackedEntity instanceof IProjectile && this.updateCounter <= 2) {
                effectiveFrequency = 1;
            } else if (cfg.smoothSquidMovement && this.trackedEntity instanceof EntitySquid) {
                effectiveFrequency = Math.min(effectiveFrequency, 2);
            }
        }
        if (effectiveFrequency < this.updateFrequency
                && this.updateFrequency < STATIC_ENTITY_INTERVAL_THRESHOLD
                && !this.trackedEntity.isAirBorne
                && !this.trackedEntity.getDataManager().isDirty()) {
            this.solosync$boostedThisTick = true;
        }
        return effectiveFrequency;
    }

    @Redirect(
            method = "updatePlayerList",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/entity/EntityTrackerEntry;ticksSinceLastForcedTeleport:I",
                    opcode = Opcodes.PUTFIELD,
                    ordinal = 0
            )
    )
    private void solosync$preserveTeleportDelayCadence(EntityTrackerEntry instance, int newValue) {
        if (newValue <= this.ticksSinceLastForcedTeleport || this.updateFrequency <= 1) {
            this.ticksSinceLastForcedTeleport = newValue;
            return;
        }
        int bucket = this.updateCounter / this.updateFrequency;
        if (this.solosync$boostedThisTick && bucket == this.solosync$lastTeleportBucket) {
            return;
        }
        this.solosync$lastTeleportBucket = bucket;
        this.ticksSinceLastForcedTeleport = newValue;
    }

    @Inject(method = "updatePlayerList", at = @At("TAIL"))
    private void solosync$decayImpulseFollowUp(List<?> players, CallbackInfo ci) {
        this.solosync$boostedThisTick = false;
        if (this.solosync$impulseFollowUpTicks > 0) {
            this.solosync$impulseFollowUpTicks--;
        }
    }

    @Unique
    private EntitySyncLodPolicy.EntitySyncCategory solosync$classifyEntity() {
        if (this.trackedEntity instanceof EntityItem || this.trackedEntity instanceof EntityXPOrb) {
            return EntitySyncLodPolicy.EntitySyncCategory.PASSIVE_DEBRIS;
        }
        if (this.trackedEntity instanceof EntityArrowGroundAccessor
                && ((EntityArrowGroundAccessor) this.trackedEntity).solosync$isInGround()) {
            return EntitySyncLodPolicy.EntitySyncCategory.STATIC_PROJECTILE;
        }
        return EntitySyncLodPolicy.EntitySyncCategory.NORMAL;
    }

    @Unique
    private double solosync$nearestPlayerDistanceSqr() {
        if (this.trackedEntity.world == null) {
            return Double.NaN;
        }
        List<EntityPlayer> players = this.trackedEntity.world.playerEntities;
        int count = players.size();
        if (count == 0) {
            return Double.NaN;
        }
        double best = Double.POSITIVE_INFINITY;
        for (int i = 0; i < count; i++) {
            double d = this.trackedEntity.getDistanceSq(players.get(i));
            if (d < best) {
                best = d;
            }
        }
        return best;
    }
}
