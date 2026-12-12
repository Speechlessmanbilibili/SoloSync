/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.AbstractArrowGroundAccessor;
import io.github.speechlessmanbilibili.solosync.core.EntitySyncLodPolicy;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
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
 * 1.20.1 服务端实体同步节流优化 Mixin。
 * 涵盖纯本地单人类型分流与超预算动态距离 LOD（平时常规生物全视距满频，掉落物/经验球与插地箭矢按类型分流）、
 * teleportDelay 原版速率保护、近战击退跨刻跟进（MC-297196）、弹射物首刻同步与鱿鱼游动同步（MC-225422）。
 */
@Mixin(ServerEntity.class)
public abstract class ServerEntityMixin {

    /** 静止挂件等极低频实体的原版同步周期阈值（原版画与展示框为 Integer.MAX_VALUE） */
    private static final int STATIC_ENTITY_INTERVAL_THRESHOLD = 1000;

    /** 判定极低频静止实体确实发生位移的平方距离阈值，与原版 ServerEntity 一致（MC-44654，128 / 4096^2） */
    private static final double STATIC_MOVE_EPSILON_SQ = 7.62939453125E-6D;

    @Shadow
    @Final
    private VecDeltaCodec positionCodec;

    @Shadow
    @Final
    private ServerLevel level;

    @Shadow
    @Final
    private Entity entity;

    @Shadow
    @Final
    private int updateInterval;

    @Shadow
    private int tickCount;

    @Shadow
    private int teleportDelay;

    @Unique
    private int solosync$impulseFollowUpTicks = 0;

    /** 标记本刻是否由 SoloSync 缩短了同步周期 */
    @Unique
    private boolean solosync$boostedThisTick = false;

    /** 上一次允许推进 teleportDelay 时的原版周期桶编号（tickCount / updateInterval） */
    @Unique
    private int solosync$lastTeleportBucket = -1;

    @Inject(method = "sendChanges", at = @At("HEAD"))
    private void solosync$trackKnockbackImpulse(CallbackInfo ci) {
        this.solosync$boostedThisTick = false;
        if (SoloSyncConfig.get().fixKnockbackSyncDelay && this.entity.hasImpulse) {
            this.solosync$impulseFollowUpTicks = 2;
        }
    }

    @Redirect(
            method = "sendChanges",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/server/level/ServerEntity;updateInterval:I",
                    opcode = Opcodes.GETFIELD
            )
    )
    private int solosync$adjustUpdateInterval(ServerEntity instance) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (this.updateInterval <= 0) {
            return this.updateInterval;
        }
        int effectiveInterval = this.updateInterval;
        if (this.updateInterval >= STATIC_ENTITY_INTERVAL_THRESHOLD) {
            // 修复 MC-44654：末地水晶、药水云等超长周期实体被传送或活塞推动时，仅在位置实际变化时放行同步 1 次
            if (cfg.fixStaticEntityTeleportSync && this.tickCount > 0
                    && this.positionCodec.delta(this.entity.trackingPosition()).lengthSqr() >= STATIC_MOVE_EPSILON_SQ) {
                effectiveInterval = 1;
            }
        } else {
            MinecraftServer server = this.level.getServer();
            if (cfg.syncEntityPositionsEveryTick && server.isSingleplayer() && !server.isPublished()) {
                TickLockstepController controller = TickLockstepController.getInstance();
                EntitySyncLodPolicy.EntitySyncCategory category = this.solosync$classifyEntity();
                double nearestDistSq = cfg.entitySyncLod ? this.solosync$nearestPlayerDistanceSqr() : 0.0;
                if (cfg.entitySyncLod
                        && this.updateInterval > 1
                        && category == EntitySyncLodPolicy.EntitySyncCategory.NORMAL
                        && Double.isFinite(nearestDistSq)
                        && nearestDistSq <= EntitySyncLodPolicy.ACTIVE_COUNT_MAX_RANGE_SQ) {
                    controller.recordTrackedNormalEntity();
                }
                boolean backpressure = cfg.entitySyncLod && controller.isBackpressureActive();
                int activeCount = cfg.entitySyncLod ? controller.getLastTrackedNormalEntityCount() : 0;
                effectiveInterval = EntitySyncLodPolicy.resolveServerInterval(
                        this.updateInterval, cfg.entitySyncLod, category, nearestDistSq,
                        backpressure, activeCount, cfg.entitySyncLodDensityBudget
                );
            }
            if (cfg.fixKnockbackSyncDelay && this.solosync$impulseFollowUpTicks > 0) {
                effectiveInterval = 1;
            } else if (cfg.fixEntitySpawnPhase && this.entity instanceof Projectile && this.tickCount <= 2) {
                effectiveInterval = 1;
            } else if (cfg.smoothSquidMovement && this.entity instanceof Squid) {
                effectiveInterval = Math.min(effectiveInterval, 2);
            }
        }
        if (effectiveInterval < this.updateInterval
                && this.updateInterval < STATIC_ENTITY_INTERVAL_THRESHOLD
                && !this.entity.hasImpulse
                && !this.entity.getEntityData().isDirty()) {
            this.solosync$boostedThisTick = true;
        }
        return effectiveInterval;
    }

    @Redirect(
            method = "sendChanges",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/server/level/ServerEntity;teleportDelay:I",
                    opcode = Opcodes.PUTFIELD,
                    ordinal = 0
            )
    )
    private void solosync$preserveTeleportDelayCadence(ServerEntity instance, int newValue) {
        if (newValue <= this.teleportDelay || this.updateInterval <= 1) {
            this.teleportDelay = newValue;
            return;
        }
        int bucket = this.tickCount / this.updateInterval;
        if (this.solosync$boostedThisTick && bucket == this.solosync$lastTeleportBucket) {
            return;
        }
        this.solosync$lastTeleportBucket = bucket;
        this.teleportDelay = newValue;
    }

    @Inject(method = "sendChanges", at = @At("TAIL"))
    private void solosync$decayImpulseFollowUp(CallbackInfo ci) {
        this.solosync$boostedThisTick = false;
        if (this.solosync$impulseFollowUpTicks > 0) {
            this.solosync$impulseFollowUpTicks--;
        }
    }

    @Unique
    private EntitySyncLodPolicy.EntitySyncCategory solosync$classifyEntity() {
        if (this.entity instanceof ItemEntity || this.entity instanceof ExperienceOrb) {
            return EntitySyncLodPolicy.EntitySyncCategory.PASSIVE_DEBRIS;
        }
        if (this.entity instanceof AbstractArrowGroundAccessor arrow && arrow.solosync$isInGround()) {
            return EntitySyncLodPolicy.EntitySyncCategory.STATIC_PROJECTILE;
        }
        return EntitySyncLodPolicy.EntitySyncCategory.NORMAL;
    }

    @Unique
    private double solosync$nearestPlayerDistanceSqr() {
        List<ServerPlayer> players = this.level.players();
        int count = players.size();
        if (count == 0) {
            return Double.NaN;
        }
        double best = Double.POSITIVE_INFINITY;
        for (int i = 0; i < count; i++) {
            double d = this.entity.distanceToSqr(players.get(i));
            if (d < best) {
                best = d;
            }
        }
        return best;
    }
}
