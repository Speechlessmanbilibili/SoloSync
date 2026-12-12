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
 * 1.21.1 服务端实体同步节流优化 Mixin。
 * <ul>
 *   <li>单人模式下启用类型分流与超预算动态距离 LOD（平时常规生物全视距满频，掉落物/经验球与插地箭矢按类型分流），并保障 teleportDelay 原版速率不加速。</li>
 *   <li>修复近战击退冲量 hasImpulse 与首次位移跨刻错拍导致的 1～4 刻滞后（MC-297196）。</li>
 *   <li>提升弹射物首刻、1.21.1 经验球（MC-278249）与鱿鱼（MC-225422）的同步实时性。</li>
 * </ul>
 */
@Mixin(ServerEntity.class)
public abstract class ServerEntityMixin {

    /** 击退冲量触发后强制立即同步的跟进刻数，覆盖“冲量写入刻”与“首次受击位移刻” */
    private static final int KNOCKBACK_FOLLOW_UP_TICKS = 2;

    /** 弹射物生成后即时同步的起始刻数上限 */
    private static final int PROJECTILE_SPAWN_SYNC_TICKS = 2;

    /** 经验球与鱿鱼压缩后的最大同步间隔（刻） */
    private static final int SMOOTH_ENTITY_MAX_INTERVAL = 2;

    /** 1.21.1 经验球抖动专项修复的作用平方距离（32 格），避免放大远处刷怪塔经验球 */
    private static final double XP_ORB_FIX_RANGE_SQ = 32.0 * 32.0;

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

    /** 击退等外力冲量发生后的跨刻跟进计数，确保首次受击位移立刻推送给客户端（MC-297196） */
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
            this.solosync$impulseFollowUpTicks = KNOCKBACK_FOLLOW_UP_TICKS;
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
            double nearestDistSq = Double.NaN;
            if (cfg.syncEntityPositionsEveryTick && server.isSingleplayer() && !server.isPublished()) {
                TickLockstepController controller = TickLockstepController.getInstance();
                EntitySyncLodPolicy.EntitySyncCategory category = this.solosync$classifyEntity();
                nearestDistSq = cfg.entitySyncLod ? this.solosync$nearestPlayerDistanceSqr() : 0.0;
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
            } else if (cfg.fixEntitySpawnPhase && this.entity instanceof Projectile && this.tickCount <= PROJECTILE_SPAWN_SYNC_TICKS) {
                effectiveInterval = 1;
            } else if (cfg.fixExperienceOrbJitter && this.entity instanceof ExperienceOrb) {
                // 纯单人且已启用实体同步 LOD 时，经验球已按 16 格 2 刻 / 32 格 4 刻与超载收缩分流，不再用固定 32 格 2 刻覆盖超载降压
                boolean handledBySingleplayerLod = cfg.syncEntityPositionsEveryTick
                        && cfg.entitySyncLod
                        && server.isSingleplayer()
                        && !server.isPublished();
                if (!handledBySingleplayerLod) {
                    double distSq = Double.isNaN(nearestDistSq) ? this.solosync$nearestPlayerDistanceSqr() : nearestDistSq;
                    if (Double.isFinite(distSq) && distSq <= XP_ORB_FIX_RANGE_SQ) {
                        effectiveInterval = Math.min(effectiveInterval, SMOOTH_ENTITY_MAX_INTERVAL);
                    }
                }
            } else if (cfg.smoothSquidMovement && this.entity instanceof Squid) {
                effectiveInterval = Math.min(effectiveInterval, SMOOTH_ENTITY_MAX_INTERVAL);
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
