/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.forge;

import io.github.speechlessmanbilibili.solosync.client.config.SoloSyncConfigScreenProvider;
import net.minecraftforge.fml.ExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;

/**
 * SoloSync 1.16.5 Forge 客户端专用初始化，向模组列表注册配置界面入口。
 */
public final class SoloSyncForgeClient {

    private SoloSyncForgeClient() {
    }

    public static void registerConfigScreen() {
        ModLoadingContext.get().registerExtensionPoint(
                ExtensionPoint.CONFIGGUIFACTORY,
                () -> (mc, parent) -> SoloSyncConfigScreenProvider.create(parent, SoloSyncForgeConfig::writeFromCoreAndSave)
        );
    }
}
