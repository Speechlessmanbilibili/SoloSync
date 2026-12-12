/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 矿车额外 2 刻强行插值移除 Mixin。
 * 原版 AbstractMinecart.lerpTo() 会将插值步数额外增加 2，造成矿车视觉位置滞后。
 */
@Mixin(AbstractMinecart.class)
public abstract class AbstractMinecartMixin {

    @Shadow
    private int lerpSteps;

    @Inject(method = "lerpTo", at = @At("TAIL"))
    private void solosync$removeExtraMinecartLerp(double x, double y, double z, float yRot, float xRot, int steps, CallbackInfo ci) {
        if (SoloSyncConfig.get().vehicleZeroExtraLerp) {
            this.lerpSteps = Math.max(1, steps);
        }
    }
}
