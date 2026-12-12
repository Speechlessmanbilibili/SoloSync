/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.fabric.config;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfigSchema;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 26.1.2 Fabric Cloth Config 可选软兼容配置界面构建器（由 SoloSyncConfigSchema 统一驱动）。
 */
public final class SoloSyncClothConfigScreen {

    private SoloSyncClothConfigScreen() {
    }

    public static Screen create(Screen parent, Runnable onSaved) {
        SoloSyncConfig cfg = SoloSyncConfig.get().copy();
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(tr("title"))
                .setSavingRunnable(() -> {
                    SoloSyncConfig.applyRuntimeValues(cfg);
                    onSaved.run();
                });
        ConfigEntryBuilder eb = builder.entryBuilder();

        for (SoloSyncConfigSchema.Category cat : SoloSyncConfigSchema.Category.values()) {
            List<SoloSyncConfigSchema.OptionSpec<?>> specs = SoloSyncConfigSchema.optionsFor(SoloSyncConfigSchema.MC_26_1_2, cat);
            if (specs.isEmpty()) {
                continue;
            }
            ConfigCategory category = builder.getOrCreateCategory(tr(cat.key));
            for (SoloSyncConfigSchema.OptionSpec<?> spec : specs) {
                addEntry(category, eb, spec, cfg);
            }
        }
        return builder.build();
    }

    private static void addEntry(ConfigCategory cat, ConfigEntryBuilder eb,
                                 SoloSyncConfigSchema.OptionSpec<?> spec, SoloSyncConfig cfg) {
        if (spec instanceof SoloSyncConfigSchema.BoolOption opt) {
            cat.addEntry(eb.startBooleanToggle(tr(opt.key), opt.get(cfg))
                    .setDefaultValue(opt.defaultValue)
                    .setTooltip(tip(opt.key))
                    .setSaveConsumer(v -> opt.set(cfg, v))
                    .build());
        } else if (spec instanceof SoloSyncConfigSchema.DoubleOption opt) {
            cat.addEntry(eb.startDoubleField(tr(opt.key), opt.get(cfg))
                    .setDefaultValue(opt.defaultValue)
                    .setMin(opt.min).setMax(opt.max)
                    .setTooltip(tip(opt.key))
                    .setSaveConsumer(v -> opt.set(cfg, v))
                    .build());
        } else if (spec instanceof SoloSyncConfigSchema.FloatOption opt) {
            cat.addEntry(eb.startFloatField(tr(opt.key), opt.get(cfg))
                    .setDefaultValue(opt.defaultValue)
                    .setMin(opt.min).setMax(opt.max)
                    .setTooltip(tip(opt.key))
                    .setSaveConsumer(v -> opt.set(cfg, v))
                    .build());
        } else if (spec instanceof SoloSyncConfigSchema.LongOption opt) {
            cat.addEntry(eb.startLongSlider(tr(opt.key), opt.get(cfg), opt.min, opt.max)
                    .setDefaultValue(opt.defaultValue)
                    .setTooltip(tip(opt.key))
                    .setSaveConsumer(v -> opt.set(cfg, v))
                    .build());
        } else if (spec instanceof SoloSyncConfigSchema.ChoiceOption opt) {
            String[] values = opt.choices.toArray(new String[0]);
            cat.addEntry(eb.startSelector(tr(opt.key), values, opt.get(cfg))
                    .setDefaultValue(opt.defaultValue)
                    .setNameProvider(val -> Component.translatable("solosync.configuration." + opt.key + "." + val))
                    .setTooltip(tip(opt.key))
                    .setSaveConsumer(v -> opt.set(cfg, v))
                    .build());
        }
    }

    private static Component tr(String key) {
        return Component.translatable("solosync.configuration." + key);
    }

    private static Component tip(String key) {
        return Component.translatable("solosync.configuration." + key + ".tooltip");
    }
}
