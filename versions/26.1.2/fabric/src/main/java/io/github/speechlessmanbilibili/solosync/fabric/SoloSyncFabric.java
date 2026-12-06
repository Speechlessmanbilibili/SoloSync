package io.github.speechlessmanbilibili.solosync.fabric;

import io.github.speechlessmanbilibili.solosync.SoloSyncCommon;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

/**
 * SoloSync 26.1.2 的 Fabric 加载器入口。
 */
public final class SoloSyncFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        FabricLoader loader = FabricLoader.getInstance();
        SoloSyncCommon.init(loader.getConfigDir(), loader::isModLoaded);
    }
}
