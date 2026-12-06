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
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 1.21.1 Fabric YetAnotherConfigLib（YACL v3）可选软兼容配置界面构建器。
 */
public final class SoloSyncYaclScreen {

    private static final List<String> GHAST_STYLES = List.of(
            SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED,
            SoloSyncConstants.GHAST_STYLE_PULSING
    );

    private SoloSyncYaclScreen() {
    }

    public static Screen create(Screen parent, Runnable onSaved) {
        SoloSyncConfig cfg = SoloSyncConfig.get().copy();

        ConfigCategory syncCat = ConfigCategory.createBuilder()
                .name(tr("sync"))
                .tooltip(tip("sync"))
                .option(boolOpt("tickLockstep", true, () -> cfg.tickLockstep, v -> cfg.tickLockstep = v))
                .option(boolOpt("unlockOnServerLag", true, () -> cfg.unlockOnServerLag, v -> cfg.unlockOnServerLag = v))
                .option(doubleOpt("lockstepRecoverySeconds", SoloSyncConstants.DEFAULT_LOCKSTEP_RECOVERY_SECONDS, 0.5, 30.0, 0.5,
                        () -> cfg.lockstepRecoverySeconds, v -> cfg.lockstepRecoverySeconds = v))
                .option(boolOpt("syncEntityPositionsEveryTick", true, () -> cfg.syncEntityPositionsEveryTick, v -> cfg.syncEntityPositionsEveryTick = v))
                .option(boolOpt("zeroTickEntitySync", true, () -> cfg.zeroTickEntitySync, v -> cfg.zeroTickEntitySync = v))
                .option(boolOpt("vehicleZeroExtraLerp", true, () -> cfg.vehicleZeroExtraLerp, v -> cfg.vehicleZeroExtraLerp = v))
                .option(boolOpt("fixEntitySpawnPhase", true, () -> cfg.fixEntitySpawnPhase, v -> cfg.fixEntitySpawnPhase = v))
                .option(boolOpt("smoothFallingBlockLanding", true, () -> cfg.smoothFallingBlockLanding, v -> cfg.smoothFallingBlockLanding = v))
                .option(longOpt("fallingBlockMaxHoldMs", SoloSyncConstants.DEFAULT_FALLING_BLOCK_MAX_HOLD_MS, 50L, 2000L, 10L,
                        () -> cfg.fallingBlockMaxHoldMs, v -> cfg.fallingBlockMaxHoldMs = v))
                .option(boolOpt("recomputePartialTickAfterClientTick", true, () -> cfg.recomputePartialTickAfterClientTick, v -> cfg.recomputePartialTickAfterClientTick = v))
                .build();

        ConfigCategory mobCat = ConfigCategory.createBuilder()
                .name(tr("mobAnimation"))
                .tooltip(tip("mobAnimation"))
                .option(boolOpt("smoothMobBodyRotation", true, () -> cfg.smoothMobBodyRotation, v -> cfg.smoothMobBodyRotation = v))
                .option(floatOpt("mobBodyEaseFactor", 0.25f, 0.05f, 1.0f, 0.01f, () -> cfg.mobBodyEaseFactor, v -> cfg.mobBodyEaseFactor = v))
                .option(boolOpt("mobYawFollowsBody", false, () -> cfg.mobYawFollowsBody, v -> cfg.mobYawFollowsBody = v))
                .option(floatOpt("mobYawFollowBodyFactor", 0.12f, 0.02f, 0.5f, 0.01f, () -> cfg.mobYawFollowBodyFactor, v -> cfg.mobYawFollowBodyFactor = v))
                .option(boolOpt("smoothMobHeadRotation", true, () -> cfg.smoothMobHeadRotation, v -> cfg.smoothMobHeadRotation = v))
                .option(floatOpt("mobHeadSlowZoneDegrees", 20.0f, 5.0f, 90.0f, 1.0f, () -> cfg.mobHeadSlowZoneDegrees, v -> cfg.mobHeadSlowZoneDegrees = v))
                .option(boolOpt("ghastChargeSwellAnimation", true, () -> cfg.ghastChargeSwellAnimation, v -> cfg.ghastChargeSwellAnimation = v))
                .option(Option.<String>createBuilder()
                        .name(tr("ghastSwellStyle"))
                        .description(OptionDescription.of(tip("ghastSwellStyle")))
                        .binding(SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED, () -> cfg.ghastSwellStyle, v -> cfg.ghastSwellStyle = v)
                        .controller(opt -> CyclingListControllerBuilder.create(opt)
                                .values(GHAST_STYLES)
                                .formatValue(val -> Component.translatable("solosync.configuration.ghastSwellStyle." + val)))
                        .build())
                .option(boolOpt("ghastFireballMouthSpawn", true, () -> cfg.ghastFireballMouthSpawn, v -> cfg.ghastFireballMouthSpawn = v))
                .option(boolOpt("fixWitherFarTargetYawJitter", true, () -> cfg.fixWitherFarTargetYawJitter, v -> cfg.fixWitherFarTargetYawJitter = v))
                .option(boolOpt("fixWitherModelAndHeads", true, () -> cfg.fixWitherModelAndHeads, v -> cfg.fixWitherModelAndHeads = v))
                .option(boolOpt("interpolateSlimeSquish", true, () -> cfg.interpolateSlimeSquish, v -> cfg.interpolateSlimeSquish = v))
                .build();

        ConfigCategory fixesCat = ConfigCategory.createBuilder()
                .name(tr("vanillaFixes"))
                .tooltip(tip("vanillaFixes"))
                .option(boolOpt("fixKnockbackSyncDelay", true, () -> cfg.fixKnockbackSyncDelay, v -> cfg.fixKnockbackSyncDelay = v))
                .option(boolOpt("fixRidingCameraLagAndBoatJitter", true, () -> cfg.fixRidingCameraLagAndBoatJitter, v -> cfg.fixRidingCameraLagAndBoatJitter = v))
                .option(boolOpt("smoothInventoryEntityPreview", true, () -> cfg.smoothInventoryEntityPreview, v -> cfg.smoothInventoryEntityPreview = v))
                .option(boolOpt("fixRapidInputPoseDoubleBounce", true, () -> cfg.fixRapidInputPoseDoubleBounce, v -> cfg.fixRapidInputPoseDoubleBounce = v))
                .option(longOpt("localInputGuardWindowMs", SoloSyncConstants.DEFAULT_LOCAL_INPUT_GUARD_WINDOW_MS,
                        SoloSyncConstants.MIN_LOCAL_INPUT_GUARD_WINDOW_MS, SoloSyncConstants.MAX_LOCAL_INPUT_GUARD_WINDOW_MS, 10L,
                        () -> cfg.localInputGuardWindowMs, v -> cfg.localInputGuardWindowMs = v))
                .option(boolOpt("fixMovingProjectileClientDeflection", true, () -> cfg.fixMovingProjectileClientDeflection, v -> cfg.fixMovingProjectileClientDeflection = v))
                .option(boolOpt("fixScreenRenderPartialTick", true, () -> cfg.fixScreenRenderPartialTick, v -> cfg.fixScreenRenderPartialTick = v))
                .option(boolOpt("smoothHoglinAndShulkerAnimations", true, () -> cfg.smoothHoglinAndShulkerAnimations, v -> cfg.smoothHoglinAndShulkerAnimations = v))
                .option(boolOpt("fixExperienceOrbJitter", true, () -> cfg.fixExperienceOrbJitter, v -> cfg.fixExperienceOrbJitter = v))
                .option(boolOpt("smoothSquidMovement", true, () -> cfg.smoothSquidMovement, v -> cfg.smoothSquidMovement = v))
                .build();

        ConfigCategory debugCat = ConfigCategory.createBuilder()
                .name(tr("debug"))
                .tooltip(tip("debug"))
                .option(boolOpt("renderServerHitboxes", false, () -> cfg.renderServerHitboxes, v -> cfg.renderServerHitboxes = v))
                .build();

        return YetAnotherConfigLib.createBuilder()
                .title(tr("title"))
                .category(syncCat)
                .category(mobCat)
                .category(fixesCat)
                .category(debugCat)
                .save(() -> {
                    SoloSyncConfig.applyRuntimeValues(cfg);
                    onSaved.run();
                })
                .build()
                .generateScreen(parent);
    }

    private static Component tr(String key) {
        return Component.translatable("solosync.configuration." + key);
    }

    private static Component tip(String key) {
        return Component.translatable("solosync.configuration." + key + ".tooltip");
    }

    private static Option<Boolean> boolOpt(String key, boolean def, Supplier<Boolean> getter, Consumer<Boolean> setter) {
        return Option.<Boolean>createBuilder()
                .name(tr(key))
                .description(OptionDescription.of(tip(key)))
                .binding(def, getter, setter)
                .controller(TickBoxControllerBuilder::create)
                .build();
    }

    private static Option<Double> doubleOpt(String key, double def, double min, double max, double step,
                                            Supplier<Double> getter, Consumer<Double> setter) {
        return Option.<Double>createBuilder()
                .name(tr(key))
                .description(OptionDescription.of(tip(key)))
                .binding(def, getter, setter)
                .controller(opt -> DoubleSliderControllerBuilder.create(opt).range(min, max).step(step))
                .build();
    }

    private static Option<Float> floatOpt(String key, float def, float min, float max, float step,
                                          Supplier<Float> getter, Consumer<Float> setter) {
        return Option.<Float>createBuilder()
                .name(tr(key))
                .description(OptionDescription.of(tip(key)))
                .binding(def, getter, setter)
                .controller(opt -> FloatSliderControllerBuilder.create(opt).range(min, max).step(step))
                .build();
    }

    private static Option<Long> longOpt(String key, long def, long min, long max, long step,
                                        Supplier<Long> getter, Consumer<Long> setter) {
        return Option.<Long>createBuilder()
                .name(tr(key))
                .description(OptionDescription.of(tip(key)))
                .binding(def, getter, setter)
                .controller(opt -> LongSliderControllerBuilder.create(opt).range(min, max).step(step))
                .build();
    }
}
