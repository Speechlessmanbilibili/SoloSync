/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.forge;

import io.github.speechlessmanbilibili.solosync.SoloSyncCommon;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * SoloSync 1.20.1 的 Forge 加载器入口。
 */
@Mod(SoloSyncConstants.MOD_ID)
public final class SoloSyncForge {

    @SuppressWarnings("removal")
    public SoloSyncForge() {
        SoloSyncCommon.initModChecker(modId -> ModList.get().isLoaded(modId));
        ModLoadingContext ctx = ModLoadingContext.get();
        // 声明为可选模组，允许仅客户端或仅服务端安装而不阻碍连接原版及其他 Forge 服务器
        ctx.registerExtensionPoint(
                IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(
                        () -> IExtensionPoint.DisplayTest.IGNORESERVERONLY,
                        (remoteVersion, isFromServer) -> true
                )
        );
        ctx.registerConfig(ModConfig.Type.COMMON, SoloSyncForgeConfig.SPEC, "solosync.toml");

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(this::onConfigLoad);
        modBus.addListener(this::onConfigReload);

        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> SoloSyncForgeClient::registerConfigScreen);
    }

    private void onConfigLoad(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == SoloSyncForgeConfig.SPEC) {
            SoloSyncForgeConfig.syncToCore();
        }
    }

    private void onConfigReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == SoloSyncForgeConfig.SPEC) {
            SoloSyncForgeConfig.syncToCore();
        }
    }
}
