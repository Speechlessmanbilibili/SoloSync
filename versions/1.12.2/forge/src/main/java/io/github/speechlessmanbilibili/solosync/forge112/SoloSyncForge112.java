/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.forge112;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.io.File;

/**
 * SoloSync 1.12.2 Forge 模组主入口，负责加载 solosync.cfg 并监听游戏内配置界面保存事件。
 */
@Mod(
        modid = SoloSyncConstants.MOD_ID,
        name = SoloSyncConstants.MOD_NAME,
        version = SoloSyncConstants.MOD_VERSION,
        clientSideOnly = false,
        acceptableRemoteVersions = "*",
        guiFactory = "io.github.speechlessmanbilibili.solosync.forge112.SoloSyncGuiFactory112",
        dependencies = "required-after:mixinbooter"
)
public final class SoloSyncForge112 {

    @Mod.EventHandler
    public void onPreInit(FMLPreInitializationEvent event) {
        File configFile = new File(event.getModConfigurationDirectory(), SoloSyncConstants.MOD_ID + ".cfg");
        SoloSyncForgeConfig112.init(configFile);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (SoloSyncConstants.MOD_ID.equals(event.getModID())) {
            // GuiConfig 仅将界面修改写入内存中的 Property，必须从内存同步并写盘，切忌重新 load 覆盖
            SoloSyncForgeConfig112.syncFromMemoryAndSave();
        }
    }
}
