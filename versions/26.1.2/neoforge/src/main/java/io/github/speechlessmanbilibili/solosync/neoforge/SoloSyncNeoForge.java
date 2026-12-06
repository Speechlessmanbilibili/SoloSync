package io.github.speechlessmanbilibili.solosync.neoforge;

import io.github.speechlessmanbilibili.solosync.SoloSyncCommon;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;

/**
 * SoloSync 26.1.2 的 NeoForge 加载器入口。
 */
@Mod(SoloSyncConstants.MOD_ID)
public final class SoloSyncNeoForge {

    public SoloSyncNeoForge() {
        SoloSyncCommon.init(FMLPaths.CONFIGDIR.get(), modId -> ModList.get().isLoaded(modId));
    }
}
