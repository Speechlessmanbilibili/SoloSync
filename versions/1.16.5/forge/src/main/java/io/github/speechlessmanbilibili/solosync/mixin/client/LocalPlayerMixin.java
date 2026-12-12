/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.LocalInputGuard;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.entity.player.ClientPlayerEntity;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.16.5 Forge 骑乘视角水平零滞后修复（MC-259512）与本地输入状态追踪 Mixin（MC-248973）。
 */
@Mixin(ClientPlayerEntity.class)
public abstract class LocalPlayerMixin {

    @Inject(method = "getViewYRot", at = @At("HEAD"), cancellable = true)
    private void solosync$useRealtimeRidingYaw(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (SoloSyncConfig.get().fixRidingCameraLagAndBoatJitter) {
            ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
            float viewYaw = partialTick == 1.0F
                    ? self.yRot
                    : MathHelper.lerp(partialTick, self.yRotO, self.yRot);
            cir.setReturnValue(viewYaw);
        }
    }

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void solosync$recordLocalInputState(CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixRapidInputPoseDoubleBounce) {
            return;
        }
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        LocalInputGuard.getInstance().recordLocalInput(self.isShiftKeyDown(), self.isSprinting(), Util.getMillis());
    }
}
