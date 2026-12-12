/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.neoforge;

import io.github.speechlessmanbilibili.solosync.SoloSyncCommon;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;

/**
 * SoloSync 26.4 的 NeoForge 加载器入口。
 */
@Mod(SoloSyncConstants.MOD_ID)
public final class SoloSyncNeoForge {

    public SoloSyncNeoForge(IEventBus modEventBus, ModContainer modContainer) {
        SoloSyncCommon.initModChecker(modId -> ModList.get().isLoaded(modId));
        // NeoForge 26.3 将原 COMMON 配置类型更名为 LOCAL，存放于 config/solosync.toml 且允许在游戏内随时编辑
        modContainer.registerConfig(ModConfig.Type.LOCAL, SoloSyncNeoForgeConfig.SPEC, "solosync.toml");
        modEventBus.addListener(this::onConfigLoad);
        modEventBus.addListener(this::onConfigReload);
    }

    private void onConfigLoad(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == SoloSyncNeoForgeConfig.SPEC) {
            SoloSyncNeoForgeConfig.syncToCore();
        }
    }

    private void onConfigReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == SoloSyncNeoForgeConfig.SPEC) {
            SoloSyncNeoForgeConfig.syncToCore();
        }
    }
}
