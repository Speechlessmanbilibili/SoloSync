/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.github.speechlessmanbilibili.solosync.client.config.SoloSyncConfigScreenProvider;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;

/**
 * 1.16.5 Fabric 的 Mod Menu 配置入口软兼容适配器。
 */
public final class SoloSyncModMenuIntegration implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> SoloSyncConfigScreenProvider.create(parent, SoloSyncConfig::save);
    }
}
