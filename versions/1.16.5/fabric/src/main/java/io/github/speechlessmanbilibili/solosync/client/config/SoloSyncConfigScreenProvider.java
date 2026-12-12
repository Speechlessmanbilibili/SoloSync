/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.client.config;

import io.github.speechlessmanbilibili.solosync.SoloSyncCommon;
import net.minecraft.client.gui.screens.Screen;

/**
 * 1.16.5 Fabric 配置界面调度器。
 * 优先兼容 Cloth Config，未安装时自动回落至轻量原生兜底配置界面。
 */
public final class SoloSyncConfigScreenProvider {

    private SoloSyncConfigScreenProvider() {
    }

    public static Screen create(Screen parent, Runnable onSaved) {
        if (SoloSyncCommon.isModLoaded("cloth-config2") || SoloSyncCommon.isModLoaded("cloth-config")) {
            try {
                return SoloSyncClothConfigScreen.create(parent, onSaved);
            } catch (Throwable ignored) {
                // 若运行时 Cloth Config 版本不兼容，安全降级至原生界面
            }
        }
        return new SoloSyncFallbackConfigScreen(parent, onSaved);
    }
}
