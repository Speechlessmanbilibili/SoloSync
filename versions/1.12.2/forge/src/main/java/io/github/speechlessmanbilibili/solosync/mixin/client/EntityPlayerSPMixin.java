/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.LocalInputGuard;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 本地玩家潜行与疾跑输入状态追踪 Mixin（MC-248973）。
 */
@Mixin(EntityPlayerSP.class)
public abstract class EntityPlayerSPMixin {

    @Inject(method = "onLivingUpdate", at = @At("TAIL"))
    private void solosync$recordLocalInputState(CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixRapidInputPoseDoubleBounce) {
            return;
        }
        EntityPlayerSP self = (EntityPlayerSP) (Object) this;
        LocalInputGuard.getInstance().recordLocalInput(
                self.isSneaking(),
                self.isSprinting(),
                Minecraft.getSystemTime()
        );
    }
}
