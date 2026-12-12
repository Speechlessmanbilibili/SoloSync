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
import net.minecraftforge.fml.ExtensionPoint;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.network.FMLNetworkConstants;
import org.apache.commons.lang3.tuple.Pair;

/**
 * SoloSync 1.16.5 的 Forge 加载器入口。
 */
@Mod(SoloSyncConstants.MOD_ID)
public final class SoloSyncForge {

    public SoloSyncForge() {
        SoloSyncCommon.initModChecker(id -> ModList.get().isLoaded(id));

        ModLoadingContext context = ModLoadingContext.get();
        // 声明客户端单边兼容，允许仅安装客户端加入未安装本模组的多人服务器
        context.registerExtensionPoint(
                ExtensionPoint.DISPLAYTEST,
                () -> Pair.of(() -> FMLNetworkConstants.IGNORESERVERONLY, (remote, isServer) -> true)
        );
        context.registerConfig(ModConfig.Type.COMMON, SoloSyncForgeConfig.SPEC, SoloSyncConstants.MOD_ID + ".toml");

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(this::onConfigLoading);
        modBus.addListener(this::onConfigReloading);

        DistExecutor.safeRunWhenOn(Dist.CLIENT, () -> SoloSyncForgeClient::registerConfigScreen);
    }

    private void onConfigLoading(ModConfig.Loading event) {
        if (event.getConfig().getSpec() == SoloSyncForgeConfig.SPEC) {
            SoloSyncForgeConfig.syncToCore();
        }
    }

    private void onConfigReloading(ModConfig.Reloading event) {
        if (event.getConfig().getSpec() == SoloSyncForgeConfig.SPEC) {
            SoloSyncForgeConfig.syncToCore();
        }
    }
}
