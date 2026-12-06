package io.github.speechlessmanbilibili.solosync.forge;

import io.github.speechlessmanbilibili.solosync.SoloSyncCommon;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

/**
 * SoloSync 1.20.1 的 Forge 加载器入口。
 */
@Mod(SoloSyncConstants.MOD_ID)
public final class SoloSyncForge {

    public SoloSyncForge() {
        SoloSyncCommon.init(FMLPaths.CONFIGDIR.get(), modId -> ModList.get().isLoaded(modId));
        // 声明为可选模组，允许仅客户端或仅服务端安装而不阻碍连接原版及其他 Forge 服务器
        ModLoadingContext.get().registerExtensionPoint(
                IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(
                        () -> IExtensionPoint.DisplayTest.IGNORESERVERONLY,
                        (remoteVersion, isFromServer) -> true
                )
        );
    }
}
