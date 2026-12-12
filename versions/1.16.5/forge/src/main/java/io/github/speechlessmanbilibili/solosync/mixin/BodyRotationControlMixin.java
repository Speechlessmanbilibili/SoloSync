/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.MobEntity;
import net.minecraft.entity.ai.controller.BodyController;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Forge 生物身体平滑跟随头部 Mixin。
 */
@Mixin(BodyController.class)
public abstract class BodyRotationControlMixin {

    /** 生物移动时身体回正的加速倍率，使奔跑转向更紧跟运动方向 */
    private static final float MOVING_BODY_EASE_MULTIPLIER = 1.6f;

    @Shadow
    @Final
    private MobEntity mob;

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
                    this.mob.yRot,
                    Math.min(1.0f, cfg.mobBodyEaseFactor * MOVING_BODY_EASE_MULTIPLIER),
                    maxHeadDiff
            );
            this.mob.yHeadRot = MathHelper.rotateIfNecessary(this.mob.yHeadRot, this.mob.yBodyRot, maxHeadDiff);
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
                this.mob.yRot = MobAnimationMath.stepYawFollowBody(
                        this.mob.yRot,
                        this.mob.yBodyRot,
                        cfg.mobYawFollowBodyFactor
                );
            }
            this.lastStableYHeadRot = this.mob.yHeadRot;
            this.headStableTime++;
        }
    }
}
