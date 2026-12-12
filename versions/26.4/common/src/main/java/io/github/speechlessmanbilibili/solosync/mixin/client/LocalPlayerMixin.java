/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.LocalInputGuard;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.4 本地玩家潜行与疾跑输入状态追踪 Mixin（MC-248973 与 MC-159163）。
 * 自 26.3 起原版已修复骑乘视角水平滞后（MC-259512），此处仅负责维护轻点输入保护时间窗。
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void solosync$recordLocalInputState(CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixRapidInputPoseDoubleBounce) {
            return;
        }
        LocalPlayer self = (LocalPlayer) (Object) this;
        LocalInputGuard.getInstance().recordLocalInput(self.isShiftKeyDown(), self.isSprinting(), Util.getMillis());
    }
}
