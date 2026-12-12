/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EntityBodyHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 生物身体平滑跟随头部 Mixin。
 */
@Mixin(EntityBodyHelper.class)
public abstract class EntityBodyHelperMixin {

    /** 生物移动时身体回正的加速倍率 */
    private static final float MOVING_BODY_EASE_MULTIPLIER = 1.6f;

    /** 原版 1.12.2 生物水平位移平方阈值，用于判断生物是否处于移动状态 */
    private static final double MOVING_THRESHOLD_SQ = 2.500000277905201E-7D;

    /** 原版 1.12.2 头部与身体最大允许偏角（度） */
    private static final float MAX_HEAD_BODY_DIFF_DEGREES = 75.0f;

    @Shadow
    @Final
    private EntityLivingBase living;

    @Shadow
    private int rotationTickCounter;

    @Shadow
    private float prevRenderYawHead;

    @Shadow
    protected abstract float computeAngleWithBound(float referenceAngle, float currentAngle, float maxDiff);

    @Inject(method = "updateRenderAngles", at = @At("HEAD"), cancellable = true)
    private void solosync$smoothBodyFollow(CallbackInfo ci) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.smoothMobBodyRotation) {
            return;
        }
        ci.cancel();

        double dx = this.living.posX - this.living.prevPosX;
        double dz = this.living.posZ - this.living.prevPosZ;
        if (dx * dx + dz * dz > MOVING_THRESHOLD_SQ) {
            this.living.renderYawOffset = MobAnimationMath.stepSmoothBodyYaw(
                    this.living.renderYawOffset,
                    this.living.rotationYaw,
                    Math.min(1.0f, cfg.mobBodyEaseFactor * MOVING_BODY_EASE_MULTIPLIER),
                    MAX_HEAD_BODY_DIFF_DEGREES
            );
            this.living.rotationYawHead = this.computeAngleWithBound(
                    this.living.renderYawOffset,
                    this.living.rotationYawHead,
                    MAX_HEAD_BODY_DIFF_DEGREES
            );
            this.prevRenderYawHead = this.living.rotationYawHead;
            this.rotationTickCounter = 0;
            return;
        }

        boolean carryingMobPassenger = !this.living.getPassengers().isEmpty()
                && this.living.getPassengers().get(0) instanceof EntityLiving;
        if (!carryingMobPassenger) {
            this.living.renderYawOffset = MobAnimationMath.stepSmoothBodyYaw(
                    this.living.renderYawOffset,
                    this.living.rotationYawHead,
                    cfg.mobBodyEaseFactor,
                    MAX_HEAD_BODY_DIFF_DEGREES
            );
            boolean hasAttackTarget = this.living instanceof EntityLiving
                    && ((EntityLiving) this.living).getAttackTarget() != null;
            if (cfg.mobYawFollowsBody && !hasAttackTarget) {
                this.living.rotationYaw = MobAnimationMath.stepYawFollowBody(
                        this.living.rotationYaw,
                        this.living.renderYawOffset,
                        cfg.mobYawFollowBodyFactor
                );
            }
            this.prevRenderYawHead = this.living.rotationYawHead;
            this.rotationTickCounter++;
        }
    }
}
