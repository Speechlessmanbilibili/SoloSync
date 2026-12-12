/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.BoatEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Forge 船只多余插值移除与乘客第三人称头部惯性恢复 Mixin（MC-122731 与 MC-258579）。
 */
@Mixin(BoatEntity.class)
public abstract class BoatMixin {

    @Shadow
    private int lerpSteps;

    @Inject(method = "lerpTo", at = @At("TAIL"))
    private void solosync$removeExtraBoatLerp(double x, double y, double z, float yRot, float xRot,
                                              int steps, boolean teleport, CallbackInfo ci) {
        if (SoloSyncConfig.get().vehicleZeroExtraLerp) {
            this.lerpSteps = Math.max(1, steps);
        }
    }

    @Redirect(
            method = "clampRotation",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;setYHeadRot(F)V"
            )
    )
    private void solosync$preservePlayerHeadInertia(Entity passenger, float clampedYaw) {
        // 玩家在 LivingEntity.aiStep 中自带平滑转头惯性，跳过船只强制覆写头部朝向即可恢复第三人称柔和转头（MC-258579）
        if (SoloSyncConfig.get().fixRidingCameraLagAndBoatJitter && passenger instanceof PlayerEntity) {
            return;
        }
        passenger.setYHeadRot(clampedYaw);
    }
}
