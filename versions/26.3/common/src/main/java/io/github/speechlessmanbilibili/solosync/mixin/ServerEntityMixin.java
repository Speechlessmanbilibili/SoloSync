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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.UpdateInterval;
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
 * 26.3 服务端实体同步节流优化 Mixin。
 * 适配 26.3 的 UpdateInterval，涵盖类型分流与超预算动态距离 LOD（平时常规生物全视距满频，
 * 掉落物/经验球与插地箭矢按类型分流）、teleportDelay 原版速率保护、近战击退跨刻跟进（MC-297196）与弹射物首刻同步。
 */
@Mixin(ServerEntity.class)
public abstract class ServerEntityMixin {

    /** 静止挂件等极低频实体的原版同步周期阈值 */
    private static final int STATIC_ENTITY_INTERVAL_THRESHOLD = 1000;

    @Shadow
    @Final
    private ServerLevel level;

    @Shadow
    @Final
    private Entity entity;

    @Shadow
    private int tickCount;

    @Shadow
    private int teleportDelay;

    @Unique
    private int solosync$impulseFollowUpTicks = 0;

    /** 标记本刻是否由 SoloSync 缩短了同步周期 */
    @Unique
    private boolean solosync$boostedThisTick = false;

    /** 本刻生效的原版实体同步周期，用于分桶维持 teleportDelay 原版推进速率 */
    @Unique
    private int solosync$currentVanillaInterval = 1;

    /** 上一次允许推进 teleportDelay 时的原版周期桶编号（tickCount / vanillaInterval） */
    @Unique
    private int solosync$lastTeleportBucket = -1;

    @Inject(method = "sendChanges", at = @At("HEAD"))
    private void solosync$trackKnockbackImpulse(CallbackInfo ci) {
        this.solosync$boostedThisTick = false;
        this.solosync$currentVanillaInterval = 1;
        if (SoloSyncConfig.get().fixKnockbackSyncDelay && this.entity.needsSync) {
            this.solosync$impulseFollowUpTicks = 2;
        }
    }

    @Redirect(
            method = "sendChanges",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/UpdateInterval;test(I)Z"
            )
    )
    private boolean solosync$shouldSyncThisTick(UpdateInterval interval, int currentTickCount) {
        if (interval == UpdateInterval.NEVER) {
            return false;
        }
        int vanillaInterval = this.entity.getType().updateInterval();
        if (vanillaInterval <= 0 || vanillaInterval >= STATIC_ENTITY_INTERVAL_THRESHOLD) {
            return interval.test(currentTickCount);
        }
        this.solosync$currentVanillaInterval = vanillaInterval;

        SoloSyncConfig cfg = SoloSyncConfig.get();
        int effectiveInterval = vanillaInterval;
        MinecraftServer server = this.level.getServer();
        if (cfg.syncEntityPositionsEveryTick && server.isSingleplayer() && !server.isPublished()) {
            TickLockstepController controller = TickLockstepController.getInstance();
            EntitySyncLodPolicy.EntitySyncCategory category = this.solosync$classifyEntity();
            double nearestDistSq = cfg.entitySyncLod ? this.solosync$nearestPlayerDistanceSqr() : 0.0;
            if (cfg.entitySyncLod
                    && vanillaInterval > 1
                    && category == EntitySyncLodPolicy.EntitySyncCategory.NORMAL
                    && Double.isFinite(nearestDistSq)
                    && nearestDistSq <= EntitySyncLodPolicy.ACTIVE_COUNT_MAX_RANGE_SQ) {
                controller.recordTrackedNormalEntity();
            }
            boolean backpressure = cfg.entitySyncLod && controller.isBackpressureActive();
            int activeCount = cfg.entitySyncLod ? controller.getLastTrackedNormalEntityCount() : 0;
            effectiveInterval = EntitySyncLodPolicy.resolveServerInterval(
                    vanillaInterval, cfg.entitySyncLod, category, nearestDistSq,
                    backpressure, activeCount, cfg.entitySyncLodDensityBudget
            );
        }
        if (cfg.fixKnockbackSyncDelay && this.solosync$impulseFollowUpTicks > 0) {
            effectiveInterval = 1;
        } else if (cfg.fixEntitySpawnPhase && this.entity instanceof Projectile && this.tickCount <= 2) {
            effectiveInterval = 1;
        }

        if (effectiveInterval < vanillaInterval) {
            if (!this.entity.needsSync && !this.entity.getEntityData().isDirty()) {
                this.solosync$boostedThisTick = true;
            }
            // 使用均匀取模节拍（如中档稳定 2-2-2 刻），避免同时响应原版 3 刻与 2 刻造成 2-1-1 不均节奏
            return (currentTickCount % effectiveInterval) == 0;
        }
        return interval.test(currentTickCount);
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
        if (newValue <= this.teleportDelay || this.solosync$currentVanillaInterval <= 1) {
            this.teleportDelay = newValue;
            return;
        }
        int bucket = this.tickCount / this.solosync$currentVanillaInterval;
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
