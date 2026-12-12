/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.forge112;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.client.IModGuiFactory;
import net.minecraftforge.fml.client.config.GuiConfig;
import net.minecraftforge.fml.client.config.IConfigElement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * SoloSync 1.12.2 Forge 原生模组列表 IModGuiFactory 配置界面工厂。
 */
public final class SoloSyncGuiFactory112 implements IModGuiFactory {

    @Override
    public void initialize(Minecraft minecraftInstance) {
        // 无需额外初始化
    }

    @Override
    public boolean hasConfigGui() {
        return true;
    }

    @Override
    public GuiScreen createConfigGui(GuiScreen parentScreen) {
        List<IConfigElement> elements = new ArrayList<>();
        Configuration cfg = SoloSyncForgeConfig112.getConfiguration();
        if (cfg != null) {
            for (String category : SoloSyncForgeConfig112.getCategoryNames()) {
                elements.add(new ConfigElement(cfg.getCategory(category)));
            }
        }
        return new GuiConfig(
                parentScreen,
                elements,
                SoloSyncConstants.MOD_ID,
                false,
                false,
                I18n.format("solosync.configuration.title")
        );
    }

    @Override
    public Set<RuntimeOptionCategoryElement> runtimeGuiCategories() {
        return Collections.emptySet();
    }
}
