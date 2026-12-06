package io.github.speechlessmanbilibili.solosync.client.config;

import com.mojang.blaze3d.matrix.MatrixStack;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.minecraft.client.gui.DialogTexts;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.util.text.IFormattableTextComponent;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TranslationTextComponent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 1.16.5 Forge 无外部配置库依赖时的轻量原生兜底配置界面。
 */
public final class SoloSyncFallbackConfigScreen extends Screen {

    private static final int ROWS_PER_PAGE = 6;
    private static final int COLS = 2;
    private static final int ITEMS_PER_PAGE = ROWS_PER_PAGE * COLS;
    private static final int TOOLTIP_MAX_WIDTH = 220;

    private static final List<Double> RECOVERY_PRESETS = Arrays.asList(0.5, 1.0, 2.0, 3.0, 5.0, 10.0, 15.0, 30.0);
    private static final List<Long> HOLD_MS_PRESETS = Arrays.asList(50L, 100L, 150L, 250L, 400L, 750L, 1000L, 2000L);
    private static final List<Long> INPUT_GUARD_MS_PRESETS = Arrays.asList(50L, 100L, 150L, 200L, 250L, 350L, 450L, 600L);
    private static final List<Float> BODY_EASE_PRESETS = Arrays.asList(0.05f, 0.10f, 0.15f, 0.20f, 0.25f, 0.35f, 0.50f, 0.75f, 1.00f);
    private static final List<Float> YAW_FOLLOW_PRESETS = Arrays.asList(0.02f, 0.05f, 0.08f, 0.12f, 0.18f, 0.25f, 0.35f, 0.50f);
    private static final List<Float> SLOW_ZONE_PRESETS = Arrays.asList(5.0f, 10.0f, 15.0f, 20.0f, 30.0f, 45.0f, 60.0f, 90.0f);
    private static final List<String> GHAST_STYLES = Arrays.asList(
            SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED,
            SoloSyncConstants.GHAST_STYLE_PULSING
    );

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
        SoloSyncConfig cfg = this.draft;
        addBool("tickLockstep", () -> cfg.tickLockstep, v -> cfg.tickLockstep = v);
        addBool("unlockOnServerLag", () -> cfg.unlockOnServerLag, v -> cfg.unlockOnServerLag = v);
        addCycle("lockstepRecoverySeconds", RECOVERY_PRESETS, () -> nearest(RECOVERY_PRESETS, cfg.lockstepRecoverySeconds),
                v -> cfg.lockstepRecoverySeconds = v, v -> new StringTextComponent(v + "s"));
        addBool("syncEntityPositionsEveryTick", () -> cfg.syncEntityPositionsEveryTick, v -> cfg.syncEntityPositionsEveryTick = v);
        addBool("zeroTickEntitySync", () -> cfg.zeroTickEntitySync, v -> cfg.zeroTickEntitySync = v);
        addBool("vehicleZeroExtraLerp", () -> cfg.vehicleZeroExtraLerp, v -> cfg.vehicleZeroExtraLerp = v);
        addBool("fixEntitySpawnPhase", () -> cfg.fixEntitySpawnPhase, v -> cfg.fixEntitySpawnPhase = v);
        addBool("smoothFallingBlockLanding", () -> cfg.smoothFallingBlockLanding, v -> cfg.smoothFallingBlockLanding = v);
        addCycle("fallingBlockMaxHoldMs", HOLD_MS_PRESETS, () -> nearestLong(HOLD_MS_PRESETS, cfg.fallingBlockMaxHoldMs),
                v -> cfg.fallingBlockMaxHoldMs = v, v -> new StringTextComponent(v + "ms"));
        addBool("recomputePartialTickAfterClientTick", () -> cfg.recomputePartialTickAfterClientTick, v -> cfg.recomputePartialTickAfterClientTick = v);

        addBool("smoothMobBodyRotation", () -> cfg.smoothMobBodyRotation, v -> cfg.smoothMobBodyRotation = v);
        addCycle("mobBodyEaseFactor", BODY_EASE_PRESETS, () -> nearestFloat(BODY_EASE_PRESETS, cfg.mobBodyEaseFactor),
                v -> cfg.mobBodyEaseFactor = v, v -> new StringTextComponent(String.format(Locale.ROOT, "%.2f", v)));
        addBool("mobYawFollowsBody", () -> cfg.mobYawFollowsBody, v -> cfg.mobYawFollowsBody = v);
        addCycle("mobYawFollowBodyFactor", YAW_FOLLOW_PRESETS, () -> nearestFloat(YAW_FOLLOW_PRESETS, cfg.mobYawFollowBodyFactor),
                v -> cfg.mobYawFollowBodyFactor = v, v -> new StringTextComponent(String.format(Locale.ROOT, "%.2f", v)));
        addBool("smoothMobHeadRotation", () -> cfg.smoothMobHeadRotation, v -> cfg.smoothMobHeadRotation = v);
        addCycle("mobHeadSlowZoneDegrees", SLOW_ZONE_PRESETS, () -> nearestFloat(SLOW_ZONE_PRESETS, cfg.mobHeadSlowZoneDegrees),
                v -> cfg.mobHeadSlowZoneDegrees = v, v -> new StringTextComponent(v.intValue() + "°"));
        addBool("ghastChargeSwellAnimation", () -> cfg.ghastChargeSwellAnimation, v -> cfg.ghastChargeSwellAnimation = v);
        addCycle("ghastSwellStyle", GHAST_STYLES, () -> cfg.ghastSwellStyle,
                v -> cfg.ghastSwellStyle = v, v -> new TranslationTextComponent("solosync.configuration.ghastSwellStyle." + v));
        addBool("ghastFireballMouthSpawn", () -> cfg.ghastFireballMouthSpawn, v -> cfg.ghastFireballMouthSpawn = v);
        addBool("fixWitherFarTargetYawJitter", () -> cfg.fixWitherFarTargetYawJitter, v -> cfg.fixWitherFarTargetYawJitter = v);
        addBool("fixWitherModelAndHeads", () -> cfg.fixWitherModelAndHeads, v -> cfg.fixWitherModelAndHeads = v);
        addBool("interpolateSlimeSquish", () -> cfg.interpolateSlimeSquish, v -> cfg.interpolateSlimeSquish = v);

        addBool("fixKnockbackSyncDelay", () -> cfg.fixKnockbackSyncDelay, v -> cfg.fixKnockbackSyncDelay = v);
        addBool("fixRidingCameraLagAndBoatJitter", () -> cfg.fixRidingCameraLagAndBoatJitter, v -> cfg.fixRidingCameraLagAndBoatJitter = v);
        addBool("smoothInventoryEntityPreview", () -> cfg.smoothInventoryEntityPreview, v -> cfg.smoothInventoryEntityPreview = v);
        addBool("fixRapidInputPoseDoubleBounce", () -> cfg.fixRapidInputPoseDoubleBounce, v -> cfg.fixRapidInputPoseDoubleBounce = v);
        addCycle("localInputGuardWindowMs", INPUT_GUARD_MS_PRESETS, () -> nearestLong(INPUT_GUARD_MS_PRESETS, cfg.localInputGuardWindowMs),
                v -> cfg.localInputGuardWindowMs = v, v -> new StringTextComponent(v + "ms"));
        addBool("fixMovingProjectileClientDeflection", () -> cfg.fixMovingProjectileClientDeflection, v -> cfg.fixMovingProjectileClientDeflection = v);
        addBool("smoothHoglinAndShulkerAnimations", () -> cfg.smoothHoglinAndShulkerAnimations, v -> cfg.smoothHoglinAndShulkerAnimations = v);
        addBool("smoothSquidMovement", () -> cfg.smoothSquidMovement, v -> cfg.smoothSquidMovement = v);
        addBool("renderServerHitboxes", () -> cfg.renderServerHitboxes, v -> cfg.renderServerHitboxes = v);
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

    private static double nearest(List<Double> presets, double value) {
        double best = presets.get(0);
        double bestDiff = Math.abs(best - value);
        for (double p : presets) {
            double d = Math.abs(p - value);
            if (d < bestDiff) {
                best = p;
                bestDiff = d;
            }
        }
        return best;
    }

    private static long nearestLong(List<Long> presets, long value) {
        long best = presets.get(0);
        long bestDiff = Math.abs(best - value);
        for (long p : presets) {
            long d = Math.abs(p - value);
            if (d < bestDiff) {
                best = p;
                bestDiff = d;
            }
        }
        return best;
    }

    private static float nearestFloat(List<Float> presets, float value) {
        float best = presets.get(0);
        float bestDiff = Math.abs(best - value);
        for (float p : presets) {
            float d = Math.abs(p - value);
            if (d < bestDiff) {
                best = p;
                bestDiff = d;
            }
        }
        return best;
    }
}
