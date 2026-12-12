/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.fabric.config;

import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.CyclingListControllerBuilder;
import dev.isxander.yacl3.api.controller.DoubleSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.FloatSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.LongSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.TickBoxControllerBuilder;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfigSchema;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 1.21.1 Fabric YetAnotherConfigLib（YACL v3）可选软兼容配置界面构建器（由 SoloSyncConfigSchema 统一驱动）。
 */
public final class SoloSyncYaclScreen {

    private SoloSyncYaclScreen() {
    }

    public static Screen create(Screen parent, Runnable onSaved) {
        SoloSyncConfig cfg = SoloSyncConfig.get().copy();
        YetAnotherConfigLib.Builder root = YetAnotherConfigLib.createBuilder()
                .title(tr("title"))
                .save(() -> {
                    SoloSyncConfig.applyRuntimeValues(cfg);
                    onSaved.run();
                });

        for (SoloSyncConfigSchema.Category cat : SoloSyncConfigSchema.Category.values()) {
            List<SoloSyncConfigSchema.OptionSpec<?>> specs = SoloSyncConfigSchema.optionsFor(SoloSyncConfigSchema.MC_1_21_1, cat);
            if (specs.isEmpty()) {
                continue;
            }
            ConfigCategory.Builder catBuilder = ConfigCategory.createBuilder()
                    .name(tr(cat.key))
                    .tooltip(tip(cat.key));
            for (SoloSyncConfigSchema.OptionSpec<?> spec : specs) {
                catBuilder.option(buildOption(spec, cfg));
            }
            root.category(catBuilder.build());
        }

        return root.build().generateScreen(parent);
    }

    private static Option<?> buildOption(SoloSyncConfigSchema.OptionSpec<?> spec, SoloSyncConfig cfg) {
        if (spec instanceof SoloSyncConfigSchema.BoolOption opt) {
            return Option.<Boolean>createBuilder()
                    .name(tr(opt.key))
                    .description(OptionDescription.of(tip(opt.key)))
                    .binding(opt.defaultValue, () -> opt.get(cfg), v -> opt.set(cfg, v))
                    .controller(TickBoxControllerBuilder::create)
                    .build();
        }
        if (spec instanceof SoloSyncConfigSchema.DoubleOption opt) {
            return Option.<Double>createBuilder()
                    .name(tr(opt.key))
                    .description(OptionDescription.of(tip(opt.key)))
                    .binding(opt.defaultValue, () -> opt.get(cfg), v -> opt.set(cfg, v))
                    .controller(o -> DoubleSliderControllerBuilder.create(o).range(opt.min, opt.max).step(opt.step))
                    .build();
        }
        if (spec instanceof SoloSyncConfigSchema.FloatOption opt) {
            return Option.<Float>createBuilder()
                    .name(tr(opt.key))
                    .description(OptionDescription.of(tip(opt.key)))
                    .binding(opt.defaultValue, () -> opt.get(cfg), v -> opt.set(cfg, v))
                    .controller(o -> FloatSliderControllerBuilder.create(o).range(opt.min, opt.max).step(opt.step))
                    .build();
        }
        if (spec instanceof SoloSyncConfigSchema.LongOption opt) {
            return Option.<Long>createBuilder()
                    .name(tr(opt.key))
                    .description(OptionDescription.of(tip(opt.key)))
                    .binding(opt.defaultValue, () -> opt.get(cfg), v -> opt.set(cfg, v))
                    .controller(o -> LongSliderControllerBuilder.create(o).range(opt.min, opt.max).step(opt.step))
                    .build();
        }
        if (spec instanceof SoloSyncConfigSchema.ChoiceOption opt) {
            return Option.<String>createBuilder()
                    .name(tr(opt.key))
                    .description(OptionDescription.of(tip(opt.key)))
                    .binding(opt.defaultValue, () -> opt.get(cfg), v -> opt.set(cfg, v))
                    .controller(o -> CyclingListControllerBuilder.create(o)
                            .values(opt.choices)
                            .formatValue(val -> Component.translatable("solosync.configuration." + opt.key + "." + val)))
                    .build();
        }
        throw new IllegalStateException("Unsupported config option type: " + spec.getClass().getName());
    }

    private static Component tr(String key) {
        return Component.translatable("solosync.configuration." + key);
    }

    private static Component tip(String key) {
        return Component.translatable("solosync.configuration." + key + ".tooltip");
    }
}
