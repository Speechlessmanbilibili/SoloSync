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
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debug.DebugColumn;
import net.minecraft.client.gui.components.debug.DebugGroupContents;
import net.minecraft.client.gui.components.debug.DebugGroups;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.4 F3 调试屏幕单行同步遥测显示 Mixin（默认关闭，按需开启）。
 * 适配 26.4 的 DebugColumn 与 DebugGroupContents 分栏绘制架构，在左侧栏新帧初始化后追加单行遥测信息。
 */
@Mixin(DebugScreenOverlay.class)
public abstract class DebugScreenOverlayMixin {

    @Shadow
    @Final
    private DebugColumn leftColumn;

    @Shadow
    @Final
    private Font font;

    @Inject(
            method = "extractRenderState",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/debug/DebugColumn;newFrame()V",
                    ordinal = 0,
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$appendTelemetryLine(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (!SoloSyncConfig.get().showDebugSyncHud) {
            return;
        }
        DebugGroupContents contents = new DebugGroupContents(DebugGroups.PRIORITY);
        contents.lines().add(TickLockstepController.getInstance().formatDebugHudLine(
                SoloSyncClientRuntime.getHeldFallingBlockCount()
        ));
        // 左侧栏绘制仅使用固定左边距，直接传入 guiWidth() 即可与原版分组无重叠堆叠
        this.leftColumn.add(contents, graphics, this.font, graphics.guiWidth());
    }
}
