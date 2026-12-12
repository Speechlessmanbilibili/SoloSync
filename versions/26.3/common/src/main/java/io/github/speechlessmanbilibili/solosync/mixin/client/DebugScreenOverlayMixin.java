/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 26.3 F3 调试屏幕单行同步遥测显示 Mixin（默认关闭，按需开启）。
 */
@Mixin(DebugScreenOverlay.class)
public abstract class DebugScreenOverlayMixin {

    @Inject(method = "extractLines", at = @At("HEAD"))
    private void solosync$appendTelemetryLine(GuiGraphicsExtractor graphics, List<String> lines,
                                              boolean isLeft, int maxWidth, CallbackInfo ci) {
        if (!isLeft || lines == null || !SoloSyncConfig.get().showDebugSyncHud) {
            return;
        }
        lines.add(TickLockstepController.getInstance().formatDebugHudLine(
                SoloSyncClientRuntime.getHeldFallingBlockCount()
        ));
    }
}
