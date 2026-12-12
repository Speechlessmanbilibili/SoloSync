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
 * SoloSync 1.20.1 的 Fabric Mod Menu 可选软兼容入口。
 * 仅在客户端同时安装 Mod Menu 时由 Fabric Loader 惰性加载，未安装时零开销且不影响启动。
 */
public final class SoloSyncModMenuIntegration implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> SoloSyncConfigScreenProvider.create(parent, SoloSyncConfig::save);
    }
}
