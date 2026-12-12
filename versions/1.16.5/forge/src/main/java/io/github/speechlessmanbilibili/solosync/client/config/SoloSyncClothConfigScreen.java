/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.client.config;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfigSchema;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TranslationTextComponent;

import java.util.List;

/**
 * 1.16.5 Forge Cloth Config 可选软兼容配置界面构建器（由 SoloSyncConfigSchema 统一驱动）。
 */
public final class SoloSyncClothConfigScreen {

    private SoloSyncClothConfigScreen() {
    }

    public static Screen create(Screen parent, Runnable onSaved) {
        final SoloSyncConfig cfg = SoloSyncConfig.get().copy();
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(tr("title"))
                .setSavingRunnable(() -> {
                    SoloSyncConfig.applyRuntimeValues(cfg);
                    onSaved.run();
                });
        ConfigEntryBuilder eb = builder.entryBuilder();

        for (SoloSyncConfigSchema.Category cat : SoloSyncConfigSchema.Category.values()) {
            List<SoloSyncConfigSchema.OptionSpec<?>> specs = SoloSyncConfigSchema.optionsFor(SoloSyncConfigSchema.MC_1_16_5, cat);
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
                                 SoloSyncConfigSchema.OptionSpec<?> spec, final SoloSyncConfig cfg) {
        if (spec instanceof SoloSyncConfigSchema.BoolOption) {
            final SoloSyncConfigSchema.BoolOption opt = (SoloSyncConfigSchema.BoolOption) spec;
            cat.addEntry(eb.startBooleanToggle(tr(opt.key), opt.get(cfg))
                    .setDefaultValue(opt.defaultValue)
                    .setTooltip(tip(opt.key))
                    .setSaveConsumer(v -> opt.set(cfg, v))
                    .build());
        } else if (spec instanceof SoloSyncConfigSchema.DoubleOption) {
            final SoloSyncConfigSchema.DoubleOption opt = (SoloSyncConfigSchema.DoubleOption) spec;
            cat.addEntry(eb.startDoubleField(tr(opt.key), opt.get(cfg))
                    .setDefaultValue(opt.defaultValue)
                    .setMin(opt.min).setMax(opt.max)
                    .setTooltip(tip(opt.key))
                    .setSaveConsumer(v -> opt.set(cfg, v))
                    .build());
        } else if (spec instanceof SoloSyncConfigSchema.FloatOption) {
            final SoloSyncConfigSchema.FloatOption opt = (SoloSyncConfigSchema.FloatOption) spec;
            cat.addEntry(eb.startFloatField(tr(opt.key), opt.get(cfg))
                    .setDefaultValue(opt.defaultValue)
                    .setMin(opt.min).setMax(opt.max)
                    .setTooltip(tip(opt.key))
                    .setSaveConsumer(v -> opt.set(cfg, v))
                    .build());
        } else if (spec instanceof SoloSyncConfigSchema.LongOption) {
            final SoloSyncConfigSchema.LongOption opt = (SoloSyncConfigSchema.LongOption) spec;
            cat.addEntry(eb.startLongSlider(tr(opt.key), opt.get(cfg), opt.min, opt.max)
                    .setDefaultValue(opt.defaultValue)
                    .setTooltip(tip(opt.key))
                    .setSaveConsumer(v -> opt.set(cfg, v))
                    .build());
        } else if (spec instanceof SoloSyncConfigSchema.ChoiceOption) {
            final SoloSyncConfigSchema.ChoiceOption opt = (SoloSyncConfigSchema.ChoiceOption) spec;
            String[] values = opt.choices.toArray(new String[0]);
            cat.addEntry(eb.startSelector(tr(opt.key), values, opt.get(cfg))
                    .setDefaultValue(opt.defaultValue)
                    .setNameProvider(val -> new TranslationTextComponent("solosync.configuration." + opt.key + "." + val))
                    .setTooltip(tip(opt.key))
                    .setSaveConsumer(v -> opt.set(cfg, v))
                    .build());
        }
    }

    private static ITextComponent tr(String key) {
        return new TranslationTextComponent("solosync.configuration." + key);
    }

    private static ITextComponent tip(String key) {
        return new TranslationTextComponent("solosync.configuration." + key + ".tooltip");
    }
}
