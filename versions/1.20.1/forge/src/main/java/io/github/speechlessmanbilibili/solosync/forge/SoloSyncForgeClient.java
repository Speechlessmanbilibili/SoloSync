/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.forge;

import io.github.speechlessmanbilibili.solosync.client.config.SoloSyncConfigScreenProvider;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;

/**
 * SoloSync 1.20.1 的 Forge 客户端配置界面注册器（独立类隔离客户端 Screen 依赖）。
 */
public final class SoloSyncForgeClient {

    private SoloSyncForgeClient() {
    }

    @SuppressWarnings("removal")
    public static void registerConfigScreen() {
        ModLoadingContext.get().registerExtensionPoint(
                ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory(
                        (minecraft, parent) -> SoloSyncConfigScreenProvider.create(
                                parent, SoloSyncForgeConfig::writeFromCoreAndSave
                        )
                )
        );
    }
}
