/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 船只多余插值移除与乘客第三人称头部惯性恢复 Mixin（MC-122731 与 MC-258579）。
 * 由于 setPositionAndRotationDirect 带有 SideOnly(Side.CLIENT) 且头部惯性恢复仅影响客户端观感，本 Mixin 仅在客户端注册。
 */
@Mixin(EntityBoat.class)
public abstract class EntityBoatMixin {

    @Shadow
    private int lerpSteps;

    @Inject(method = "setPositionAndRotationDirect", at = @At("TAIL"))
    private void solosync$removeExtraBoatLerp(double x, double y, double z, float yaw, float pitch,
                                              int posRotationIncrements, boolean teleport, CallbackInfo ci) {
        if (SoloSyncConfig.get().vehicleZeroExtraLerp) {
            this.lerpSteps = Math.max(1, posRotationIncrements);
        }
    }

    @Redirect(
            method = "applyYawToEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;setRotationYawHead(F)V"
            )
    )
    private void solosync$preservePlayerHeadInertia(Entity passenger, float clampedYaw) {
        // 玩家在 EntityLivingBase.onLivingUpdate 中自带平滑转头惯性，跳过船只强制覆写头部朝向即可恢复第三人称柔和转头（MC-258579）
        if (SoloSyncConfig.get().fixRidingCameraLagAndBoatJitter && passenger instanceof EntityPlayer) {
            return;
        }
        passenger.setRotationYawHead(clampedYaw);
    }
}
