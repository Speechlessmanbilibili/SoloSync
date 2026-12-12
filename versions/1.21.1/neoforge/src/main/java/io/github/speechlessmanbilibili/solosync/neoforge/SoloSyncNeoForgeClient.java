/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.neoforge;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * SoloSync 1.21.1 的 NeoForge 客户端入口，注册 NeoForge 原生自带配置界面。
 */
@Mod(value = SoloSyncConstants.MOD_ID, dist = Dist.CLIENT)
public final class SoloSyncNeoForgeClient {

    public SoloSyncNeoForgeClient(ModContainer modContainer) {
        modContainer.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
