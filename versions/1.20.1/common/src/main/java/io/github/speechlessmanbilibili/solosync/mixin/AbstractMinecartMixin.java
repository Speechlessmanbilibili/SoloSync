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
 * 1.20.1 矿车额外 2 刻强行插值移除 Mixin。
 */
@Mixin(AbstractMinecart.class)
public abstract class AbstractMinecartMixin {

    @Shadow
    private int lSteps;

    @Inject(method = "lerpTo", at = @At("TAIL"))
    private void solosync$removeExtraMinecartLerp(double x, double y, double z, float yRot, float xRot,
                                                  int steps, boolean teleport, CallbackInfo ci) {
        if (SoloSyncConfig.get().vehicleZeroExtraLerp) {
            this.lSteps = Math.max(1, steps);
        }
    }
}
