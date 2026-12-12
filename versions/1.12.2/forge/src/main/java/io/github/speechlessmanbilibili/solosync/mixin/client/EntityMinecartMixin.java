/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.item.EntityMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 矿车额外 2 刻强行插值移除 Mixin。
 * 由于 setPositionAndRotationDirect 在 1.12.2 中带有 SideOnly(Side.CLIENT)，本 Mixin 仅在客户端注册。
 */
@Mixin(EntityMinecart.class)
public abstract class EntityMinecartMixin {

    @Shadow
    private int turnProgress;

    @Inject(method = "setPositionAndRotationDirect", at = @At("TAIL"))
    private void solosync$removeExtraMinecartLerp(double x, double y, double z, float yaw, float pitch,
                                                  int posRotationIncrements, boolean teleport, CallbackInfo ci) {
        if (SoloSyncConfig.get().vehicleZeroExtraLerp) {
            this.turnProgress = Math.max(1, posRotationIncrements);
        }
    }
}
