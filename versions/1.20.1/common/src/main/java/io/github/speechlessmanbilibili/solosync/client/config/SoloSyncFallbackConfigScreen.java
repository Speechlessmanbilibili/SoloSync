/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.client.config;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfigSchema;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 1.20.1 无外部配置库依赖时的轻量原生兜底配置界面（由 SoloSyncConfigSchema 统一驱动）。
 * 当未安装 YACL 与 Cloth Config 时仍可在游戏内分页调整全部核心开关与档位参数。
 */
public final class SoloSyncFallbackConfigScreen extends Screen {

    private static final int ROWS_PER_PAGE = 6;
    private static final int COLS = 2;
    private static final int ITEMS_PER_PAGE = ROWS_PER_PAGE * COLS;

    private final Screen parent;
    private final Runnable onSaved;
    private final List<EntryFactory> entries = new ArrayList<>();
    private SoloSyncConfig draft;
    private int page = 0;

    @FunctionalInterface
    private interface EntryFactory {
        AbstractWidget create(int x, int y, int width, int height);
    }

    public SoloSyncFallbackConfigScreen(Screen parent, Runnable onSaved) {
        super(Component.translatable("solosync.configuration.title"));
        this.parent = parent;
        this.onSaved = onSaved;
        this.draft = SoloSyncConfig.get().copy();
        this.registerEntries();
    }

    private void registerEntries() {
        SoloSyncConfig cfg = this.draft;
        for (SoloSyncConfigSchema.OptionSpec<?> spec : SoloSyncConfigSchema.optionsForVersion(SoloSyncConfigSchema.MC_1_20_1)) {
            if (spec instanceof SoloSyncConfigSchema.BoolOption opt) {
                addBool(opt.key, () -> opt.get(cfg), v -> opt.set(cfg, v));
            } else if (spec instanceof SoloSyncConfigSchema.DoubleOption opt) {
                addCycle(opt.key, opt.presets, () -> SoloSyncConfigSchema.nearestDouble(opt.presets, opt.get(cfg)),
                        v -> opt.set(cfg, v), v -> formatNumber(opt.displayFormat, v));
            } else if (spec instanceof SoloSyncConfigSchema.FloatOption opt) {
                addCycle(opt.key, opt.presets, () -> SoloSyncConfigSchema.nearestFloat(opt.presets, opt.get(cfg)),
                        v -> opt.set(cfg, v), v -> formatNumber(opt.displayFormat, v));
            } else if (spec instanceof SoloSyncConfigSchema.LongOption opt) {
                addCycle(opt.key, opt.presets, () -> SoloSyncConfigSchema.nearestLong(opt.presets, opt.get(cfg)),
                        v -> opt.set(cfg, v), v -> formatNumber(opt.displayFormat, v));
            } else if (spec instanceof SoloSyncConfigSchema.ChoiceOption opt) {
                addCycle(opt.key, opt.choices, () -> opt.get(cfg), v -> opt.set(cfg, v),
                        v -> Component.translatable("solosync.configuration." + opt.key + "." + v));
            }
        }
    }

    private static Component formatNumber(SoloSyncConfigSchema.DisplayFormat format, Number value) {
        return switch (format) {
            case SECONDS -> Component.literal(value + "s");
            case MILLIS -> Component.literal(value + "ms");
            case BLOCKS -> Component.translatable("solosync.configuration.unit.blocks", value);
            case DECIMAL_2 -> Component.literal(String.format(Locale.ROOT, "%.2f", value.doubleValue()));
            case DEGREES -> Component.literal(value.intValue() + "°");
            default -> Component.literal(String.valueOf(value));
        };
    }

    private void addBool(String key, Supplier<Boolean> getter, Consumer<Boolean> setter) {
        entries.add((x, y, w, h) -> CycleButton.onOffBuilder(getter.get())
                .withTooltip(val -> Tooltip.create(Component.translatable("solosync.configuration." + key + ".tooltip")))
                .create(x, y, w, h, Component.translatable("solosync.configuration." + key), (btn, val) -> setter.accept(val)));
    }

    private <T> void addCycle(String key, List<T> values, Supplier<T> getter, Consumer<T> setter,
                              Function<T, Component> formatter) {
        entries.add((x, y, w, h) -> CycleButton.<T>builder(formatter)
                .withValues(values)
                .withInitialValue(getter.get())
                .withTooltip(val -> Tooltip.create(Component.translatable("solosync.configuration." + key + ".tooltip")))
                .create(x, y, w, h, Component.translatable("solosync.configuration." + key), (btn, val) -> setter.accept(val)));
    }

    @Override
    protected void init() {
        int totalPages = Math.max(1, (entries.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);
        if (page >= totalPages) {
            page = totalPages - 1;
        }
        int colW = Math.min(200, (this.width - 36) / 2);
        int leftX = this.width / 2 - colW - 4;
        int rightX = this.width / 2 + 4;
        int startY = 34;
        int startIdx = page * ITEMS_PER_PAGE;
        int endIdx = Math.min(entries.size(), startIdx + ITEMS_PER_PAGE);

        for (int i = startIdx; i < endIdx; i++) {
            int local = i - startIdx;
            int col = local % COLS;
            int row = local / COLS;
            int x = col == 0 ? leftX : rightX;
            int y = startY + row * 24;
            this.addRenderableWidget(entries.get(i).create(x, y, colW, 20));
        }

        int footerY = this.height - 28;
        int centerX = this.width / 2;
        Button prevBtn = Button.builder(Component.literal("<"), b -> {
            if (page > 0) {
                page--;
                this.rebuildWidgets();
            }
        }).bounds(centerX - 158, footerY, 22, 20).build();
        prevBtn.active = page > 0;
        this.addRenderableWidget(prevBtn);

        Button nextBtn = Button.builder(Component.literal(">"), b -> {
            if (page + 1 < totalPages) {
                page++;
                this.rebuildWidgets();
            }
        }).bounds(centerX - 132, footerY, 22, 20).build();
        nextBtn.active = page + 1 < totalPages;
        this.addRenderableWidget(nextBtn);

        this.addRenderableWidget(Button.builder(Component.translatable("solosync.configuration.button.reset"), b -> {
            this.draft = new SoloSyncConfig();
            this.entries.clear();
            this.registerEntries();
            this.rebuildWidgets();
        }).bounds(centerX - 104, footerY, 82, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("solosync.configuration.button.cancel"), b -> {
            this.onClose();
        }).bounds(centerX - 18, footerY, 68, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("solosync.configuration.button.save"), b -> {
            SoloSyncConfig.applyRuntimeValues(this.draft);
            this.onSaved.run();
            this.onClose();
        }).bounds(centerX + 54, footerY, 104, 20).build());
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics);
        int totalPages = Math.max(1, (entries.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);
        Component header = this.title.copy().append(" (" + (page + 1) + "/" + totalPages + ")");
        guiGraphics.drawCenteredString(this.font, header, this.width / 2, 12, 0xFFFFFF);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
