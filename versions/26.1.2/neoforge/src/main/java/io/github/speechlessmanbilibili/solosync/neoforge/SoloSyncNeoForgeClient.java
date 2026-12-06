package io.github.speechlessmanbilibili.solosync.neoforge;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * SoloSync 26.1.2 的 NeoForge 客户端入口，注册 NeoForge 原生自带配置界面。
 */
@Mod(value = SoloSyncConstants.MOD_ID, dist = Dist.CLIENT)
public final class SoloSyncNeoForgeClient {

    public SoloSyncNeoForgeClient(ModContainer modContainer) {
        modContainer.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
