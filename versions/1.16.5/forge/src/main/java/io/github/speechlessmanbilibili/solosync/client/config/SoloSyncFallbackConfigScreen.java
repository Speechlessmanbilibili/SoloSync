/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.client.config;

import com.mojang.blaze3d.matrix.MatrixStack;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfigSchema;
import net.minecraft.client.gui.DialogTexts;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.util.text.IFormattableTextComponent;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TranslationTextComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 1.16.5 Forge 无外部配置库依赖时的轻量原生兜底配置界面（由 SoloSyncConfigSchema 统一驱动）。
 */
public final class SoloSyncFallbackConfigScreen extends Screen {

    private static final int ROWS_PER_PAGE = 6;
    private static final int COLS = 2;
    private static final int ITEMS_PER_PAGE = ROWS_PER_PAGE * COLS;
    private static final int TOOLTIP_MAX_WIDTH = 220;

    private final Screen parent;
    private final Runnable onSaved;
    private final List<EntryFactory> entries = new ArrayList<>();
    private SoloSyncConfig draft;
    private int page = 0;

    @FunctionalInterface
    private interface EntryFactory {
        Button create(int x, int y, int width, int height);
    }

    public SoloSyncFallbackConfigScreen(Screen parent, Runnable onSaved) {
        super(new TranslationTextComponent("solosync.configuration.title"));
        this.parent = parent;
        this.onSaved = onSaved;
        this.draft = SoloSyncConfig.get().copy();
        this.registerEntries();
    }

    private void registerEntries() {
        final SoloSyncConfig cfg = this.draft;
        for (SoloSyncConfigSchema.OptionSpec<?> spec : SoloSyncConfigSchema.optionsForVersion(SoloSyncConfigSchema.MC_1_16_5)) {
            if (spec instanceof SoloSyncConfigSchema.BoolOption) {
                final SoloSyncConfigSchema.BoolOption opt = (SoloSyncConfigSchema.BoolOption) spec;
                addBool(opt.key, () -> opt.get(cfg), v -> opt.set(cfg, v));
            } else if (spec instanceof SoloSyncConfigSchema.DoubleOption) {
                final SoloSyncConfigSchema.DoubleOption opt = (SoloSyncConfigSchema.DoubleOption) spec;
                addCycle(opt.key, opt.presets, () -> SoloSyncConfigSchema.nearestDouble(opt.presets, opt.get(cfg)),
                        v -> opt.set(cfg, v), v -> formatNumber(opt.displayFormat, v));
            } else if (spec instanceof SoloSyncConfigSchema.FloatOption) {
                final SoloSyncConfigSchema.FloatOption opt = (SoloSyncConfigSchema.FloatOption) spec;
                addCycle(opt.key, opt.presets, () -> SoloSyncConfigSchema.nearestFloat(opt.presets, opt.get(cfg)),
                        v -> opt.set(cfg, v), v -> formatNumber(opt.displayFormat, v));
            } else if (spec instanceof SoloSyncConfigSchema.LongOption) {
                final SoloSyncConfigSchema.LongOption opt = (SoloSyncConfigSchema.LongOption) spec;
                addCycle(opt.key, opt.presets, () -> SoloSyncConfigSchema.nearestLong(opt.presets, opt.get(cfg)),
                        v -> opt.set(cfg, v), v -> formatNumber(opt.displayFormat, v));
            } else if (spec instanceof SoloSyncConfigSchema.ChoiceOption) {
                final SoloSyncConfigSchema.ChoiceOption opt = (SoloSyncConfigSchema.ChoiceOption) spec;
                addCycle(opt.key, opt.choices, () -> opt.get(cfg), v -> opt.set(cfg, v),
                        v -> new TranslationTextComponent("solosync.configuration." + opt.key + "." + v));
            }
        }
    }

    private static ITextComponent formatNumber(SoloSyncConfigSchema.DisplayFormat format, Number value) {
        switch (format) {
            case SECONDS:
                return new StringTextComponent(value + "s");
            case MILLIS:
                return new StringTextComponent(value + "ms");
            case BLOCKS:
                return new TranslationTextComponent("solosync.configuration.unit.blocks", value);
            case DECIMAL_2:
                return new StringTextComponent(String.format(Locale.ROOT, "%.2f", value.doubleValue()));
            case DEGREES:
                return new StringTextComponent(value.intValue() + "°");
            default:
                return new StringTextComponent(String.valueOf(value));
        }
    }

    private void addBool(String key, Supplier<Boolean> getter, Consumer<Boolean> setter) {
        ITextComponent label = new TranslationTextComponent("solosync.configuration." + key);
        ITextComponent tooltip = new TranslationTextComponent("solosync.configuration." + key + ".tooltip");
        entries.add((x, y, w, h) -> new Button(
                x, y, w, h,
                DialogTexts.optionStatus(label, getter.get()),
                btn -> {
                    boolean next = !getter.get();
                    setter.accept(next);
                    btn.setMessage(DialogTexts.optionStatus(label, next));
                },
                (btn, poseStack, mouseX, mouseY) -> this.renderTooltip(poseStack, this.font.split(tooltip, TOOLTIP_MAX_WIDTH), mouseX, mouseY)
        ));
    }

    private <T> void addCycle(String key, List<T> values, Supplier<T> getter, Consumer<T> setter,
                              Function<T, ITextComponent> formatter) {
        ITextComponent label = new TranslationTextComponent("solosync.configuration." + key);
        ITextComponent tooltip = new TranslationTextComponent("solosync.configuration." + key + ".tooltip");
        entries.add((x, y, w, h) -> new Button(
                x, y, w, h,
                formatCycleLabel(label, formatter.apply(getter.get())),
                btn -> {
                    T current = getter.get();
                    int idx = values.indexOf(current);
                    T next = values.get((idx + 1) % values.size());
                    setter.accept(next);
                    btn.setMessage(formatCycleLabel(label, formatter.apply(next)));
                },
                (btn, poseStack, mouseX, mouseY) -> this.renderTooltip(poseStack, this.font.split(tooltip, TOOLTIP_MAX_WIDTH), mouseX, mouseY)
        ));
    }

    private static ITextComponent formatCycleLabel(ITextComponent label, ITextComponent value) {
        return ((IFormattableTextComponent) label.copy()).append(": ").append(value);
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
            this.addButton(entries.get(i).create(x, y, colW, 20));
        }

        int footerY = this.height - 28;
        int centerX = this.width / 2;
        Button prevBtn = new Button(centerX - 158, footerY, 22, 20, new StringTextComponent("<"), b -> {
            if (page > 0) {
                page--;
                this.rebuildPage();
            }
        });
        prevBtn.active = page > 0;
        this.addButton(prevBtn);

        Button nextBtn = new Button(centerX - 132, footerY, 22, 20, new StringTextComponent(">"), b -> {
            if (page + 1 < totalPages) {
                page++;
                this.rebuildPage();
            }
        });
        nextBtn.active = page + 1 < totalPages;
        this.addButton(nextBtn);

        this.addButton(new Button(centerX - 104, footerY, 82, 20,
                new TranslationTextComponent("solosync.configuration.button.reset"), b -> {
            this.draft = new SoloSyncConfig();
            this.entries.clear();
            this.registerEntries();
            this.rebuildPage();
        }));

        this.addButton(new Button(centerX - 18, footerY, 68, 20,
                new TranslationTextComponent("solosync.configuration.button.cancel"), b -> this.onClose()));

        this.addButton(new Button(centerX + 54, footerY, 104, 20,
                new TranslationTextComponent("solosync.configuration.button.save"), b -> {
            SoloSyncConfig.applyRuntimeValues(this.draft);
            this.onSaved.run();
            this.onClose();
        }));
    }

    private void rebuildPage() {
        this.buttons.clear();
        this.children.clear();
        this.init();
    }

    @Override
    public void render(MatrixStack poseStack, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(poseStack);
        int totalPages = Math.max(1, (entries.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);
        ITextComponent header = ((IFormattableTextComponent) this.title.copy()).append(" (" + (page + 1) + "/" + totalPages + ")");
        drawCenteredString(poseStack, this.font, header, this.width / 2, 12, 0xFFFFFF);
        super.render(poseStack, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
