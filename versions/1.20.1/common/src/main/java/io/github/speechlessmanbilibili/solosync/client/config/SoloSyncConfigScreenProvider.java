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
 * 1.20.1 游戏内配置界面路由分发器。
 * 优先按软兼容顺序调用 YACL 或 Cloth Config；若均未安装则自动回退到内置原生控件配置页。
 */
public final class SoloSyncConfigScreenProvider {

    private SoloSyncConfigScreenProvider() {
    }

    /**
     * 创建适合当前环境的 SoloSync 游戏内配置界面。
     *
     * @param parent  父界面
     * @param onSaved 保存回调（Fabric 写回 solosync.json，Forge 写回 solosync.toml）
     * @return 配置界面实例
     */
    public static Screen create(Screen parent, Runnable onSaved) {
        if (SoloSyncCommon.isModLoaded("yet_another_config_lib_v3")) {
            try {
                return SoloSyncYaclScreen.create(parent, onSaved);
            } catch (LinkageError | RuntimeException ignored) {
                // YACL 版本不兼容时优雅降级，避免阻塞玩家修改配置
            }
        }
        if (SoloSyncCommon.isModLoaded("cloth-config")
                || SoloSyncCommon.isModLoaded("cloth-config2")
                || SoloSyncCommon.isModLoaded("cloth_config")) {
            try {
                return SoloSyncClothConfigScreen.create(parent, onSaved);
            } catch (LinkageError | RuntimeException ignored) {
                // Cloth Config 版本不兼容时优雅降级到原生兜底页
            }
        }
        return new SoloSyncFallbackConfigScreen(parent, onSaved);
    }
}
