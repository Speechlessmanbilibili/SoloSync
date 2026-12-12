/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.21.1 生物身体平滑跟随头部 Mixin。
 * 消除原版站立时必须转头超过 15 度才分阶跳动的生硬观感，改为每刻缓动连续追随。
 */
@Mixin(BodyRotationControl.class)
public abstract class BodyRotationControlMixin {

    /** 移动状态下相对静止态的身体追随倍率，保持行进转向跟手 */
    private static final float MOVING_EASE_MULTIPLIER = 1.6f;

    @Shadow
    @Final
    private Mob mob;

    @Shadow
    private int headStableTime;

    @Shadow
    private float lastStableYHeadRot;

    @Shadow
    protected abstract boolean isMoving();

    @Shadow
    protected abstract boolean notCarryingMobPassengers();

    @Inject(method = "clientTick", at = @At("HEAD"), cancellable = true)
    private void solosync$smoothBodyFollow(CallbackInfo ci) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.smoothMobBodyRotation) {
            return;
        }
        ci.cancel();

        float maxHeadDiff = Math.max(0.0f, (float) this.mob.getMaxHeadYRot());
        if (this.isMoving()) {
            this.mob.yBodyRot = MobAnimationMath.stepSmoothBodyYaw(
                    this.mob.yBodyRot,
                    this.mob.getYRot(),
                    Math.min(1.0f, cfg.mobBodyEaseFactor * MOVING_EASE_MULTIPLIER),
                    maxHeadDiff
            );
            this.mob.yHeadRot = Mth.rotateIfNecessary(this.mob.yHeadRot, this.mob.yBodyRot, maxHeadDiff);
            this.lastStableYHeadRot = this.mob.yHeadRot;
            this.headStableTime = 0;
            return;
        }

        if (this.notCarryingMobPassengers()) {
            this.mob.yBodyRot = MobAnimationMath.stepSmoothBodyYaw(
                    this.mob.yBodyRot,
                    this.mob.yHeadRot,
                    cfg.mobBodyEaseFactor,
                    maxHeadDiff
            );
            if (cfg.mobYawFollowsBody && this.mob.getTarget() == null) {
                float nextYaw = MobAnimationMath.stepYawFollowBody(
                        this.mob.getYRot(),
                        this.mob.yBodyRot,
                        cfg.mobYawFollowBodyFactor
                );
                this.mob.setYRot(nextYaw);
            }
            this.lastStableYHeadRot = this.mob.yHeadRot;
            this.headStableTime++;
        }
    }
}
