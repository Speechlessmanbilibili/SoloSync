package dev.solosync.fabric;

import dev.solosync.SoloSyncCommon;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

/**
 * SoloSync 1.16.5 的 Fabric 加载器入口。
 */
public final class SoloSyncFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        FabricLoader loader = FabricLoader.getInstance();
        SoloSyncCommon.init(loader.getConfigDir(), loader::isModLoaded);
    }
}
