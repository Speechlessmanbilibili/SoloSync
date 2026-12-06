package io.github.speechlessmanbilibili.solosync.fabric.config;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/**
 * 1.21.1 Fabric Cloth Config 可选软兼容配置界面构建器。
 */
public final class SoloSyncClothConfigScreen {

    private static final String[] GHAST_STYLES = {
            SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED,
            SoloSyncConstants.GHAST_STYLE_PULSING
    };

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

        ConfigCategory sync = builder.getOrCreateCategory(tr("sync"));
        addBool(sync, eb, "tickLockstep", cfg.tickLockstep, true, v -> cfg.tickLockstep = v);
        addBool(sync, eb, "unlockOnServerLag", cfg.unlockOnServerLag, true, v -> cfg.unlockOnServerLag = v);
        sync.addEntry(eb.startDoubleField(tr("lockstepRecoverySeconds"), cfg.lockstepRecoverySeconds)
                .setDefaultValue(SoloSyncConstants.DEFAULT_LOCKSTEP_RECOVERY_SECONDS)
                .setMin(0.5).setMax(30.0)
                .setTooltip(tip("lockstepRecoverySeconds"))
                .setSaveConsumer(v -> cfg.lockstepRecoverySeconds = v).build());
        addBool(sync, eb, "syncEntityPositionsEveryTick", cfg.syncEntityPositionsEveryTick, true, v -> cfg.syncEntityPositionsEveryTick = v);
        addBool(sync, eb, "zeroTickEntitySync", cfg.zeroTickEntitySync, true, v -> cfg.zeroTickEntitySync = v);
        addBool(sync, eb, "vehicleZeroExtraLerp", cfg.vehicleZeroExtraLerp, true, v -> cfg.vehicleZeroExtraLerp = v);
        addBool(sync, eb, "fixEntitySpawnPhase", cfg.fixEntitySpawnPhase, true, v -> cfg.fixEntitySpawnPhase = v);
        addBool(sync, eb, "smoothFallingBlockLanding", cfg.smoothFallingBlockLanding, true, v -> cfg.smoothFallingBlockLanding = v);
        sync.addEntry(eb.startLongSlider(tr("fallingBlockMaxHoldMs"), cfg.fallingBlockMaxHoldMs, 50L, 2000L)
                .setDefaultValue(SoloSyncConstants.DEFAULT_FALLING_BLOCK_MAX_HOLD_MS)
                .setTooltip(tip("fallingBlockMaxHoldMs"))
                .setSaveConsumer(v -> cfg.fallingBlockMaxHoldMs = v).build());
        addBool(sync, eb, "recomputePartialTickAfterClientTick", cfg.recomputePartialTickAfterClientTick, true, v -> cfg.recomputePartialTickAfterClientTick = v);

        ConfigCategory mob = builder.getOrCreateCategory(tr("mobAnimation"));
        addBool(mob, eb, "smoothMobBodyRotation", cfg.smoothMobBodyRotation, true, v -> cfg.smoothMobBodyRotation = v);
        mob.addEntry(eb.startFloatField(tr("mobBodyEaseFactor"), cfg.mobBodyEaseFactor)
                .setDefaultValue(0.25f).setMin(0.05f).setMax(1.0f)
                .setTooltip(tip("mobBodyEaseFactor"))
                .setSaveConsumer(v -> cfg.mobBodyEaseFactor = v).build());
        addBool(mob, eb, "mobYawFollowsBody", cfg.mobYawFollowsBody, false, v -> cfg.mobYawFollowsBody = v);
        mob.addEntry(eb.startFloatField(tr("mobYawFollowBodyFactor"), cfg.mobYawFollowBodyFactor)
                .setDefaultValue(0.12f).setMin(0.02f).setMax(0.5f)
                .setTooltip(tip("mobYawFollowBodyFactor"))
                .setSaveConsumer(v -> cfg.mobYawFollowBodyFactor = v).build());
        addBool(mob, eb, "smoothMobHeadRotation", cfg.smoothMobHeadRotation, true, v -> cfg.smoothMobHeadRotation = v);
        mob.addEntry(eb.startFloatField(tr("mobHeadSlowZoneDegrees"), cfg.mobHeadSlowZoneDegrees)
                .setDefaultValue(20.0f).setMin(5.0f).setMax(90.0f)
                .setTooltip(tip("mobHeadSlowZoneDegrees"))
                .setSaveConsumer(v -> cfg.mobHeadSlowZoneDegrees = v).build());
        addBool(mob, eb, "ghastChargeSwellAnimation", cfg.ghastChargeSwellAnimation, true, v -> cfg.ghastChargeSwellAnimation = v);
        mob.addEntry(eb.startSelector(tr("ghastSwellStyle"), GHAST_STYLES, cfg.ghastSwellStyle)
                .setDefaultValue(SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED)
                .setNameProvider(val -> Component.translatable("solosync.configuration.ghastSwellStyle." + val))
                .setTooltip(tip("ghastSwellStyle"))
                .setSaveConsumer(v -> cfg.ghastSwellStyle = v).build());
        addBool(mob, eb, "ghastFireballMouthSpawn", cfg.ghastFireballMouthSpawn, true, v -> cfg.ghastFireballMouthSpawn = v);
        addBool(mob, eb, "fixWitherFarTargetYawJitter", cfg.fixWitherFarTargetYawJitter, true, v -> cfg.fixWitherFarTargetYawJitter = v);
        addBool(mob, eb, "fixWitherModelAndHeads", cfg.fixWitherModelAndHeads, true, v -> cfg.fixWitherModelAndHeads = v);
        addBool(mob, eb, "interpolateSlimeSquish", cfg.interpolateSlimeSquish, true, v -> cfg.interpolateSlimeSquish = v);

        ConfigCategory fixes = builder.getOrCreateCategory(tr("vanillaFixes"));
        addBool(fixes, eb, "fixKnockbackSyncDelay", cfg.fixKnockbackSyncDelay, true, v -> cfg.fixKnockbackSyncDelay = v);
        addBool(fixes, eb, "fixRidingCameraLagAndBoatJitter", cfg.fixRidingCameraLagAndBoatJitter, true, v -> cfg.fixRidingCameraLagAndBoatJitter = v);
        addBool(fixes, eb, "smoothInventoryEntityPreview", cfg.smoothInventoryEntityPreview, true, v -> cfg.smoothInventoryEntityPreview = v);
        addBool(fixes, eb, "fixRapidInputPoseDoubleBounce", cfg.fixRapidInputPoseDoubleBounce, true, v -> cfg.fixRapidInputPoseDoubleBounce = v);
        fixes.addEntry(eb.startLongSlider(tr("localInputGuardWindowMs"), cfg.localInputGuardWindowMs,
                        SoloSyncConstants.MIN_LOCAL_INPUT_GUARD_WINDOW_MS, SoloSyncConstants.MAX_LOCAL_INPUT_GUARD_WINDOW_MS)
                .setDefaultValue(SoloSyncConstants.DEFAULT_LOCAL_INPUT_GUARD_WINDOW_MS)
                .setTooltip(tip("localInputGuardWindowMs"))
                .setSaveConsumer(v -> cfg.localInputGuardWindowMs = v).build());
        addBool(fixes, eb, "fixMovingProjectileClientDeflection", cfg.fixMovingProjectileClientDeflection, true, v -> cfg.fixMovingProjectileClientDeflection = v);
        addBool(fixes, eb, "fixScreenRenderPartialTick", cfg.fixScreenRenderPartialTick, true, v -> cfg.fixScreenRenderPartialTick = v);
        addBool(fixes, eb, "smoothHoglinAndShulkerAnimations", cfg.smoothHoglinAndShulkerAnimations, true, v -> cfg.smoothHoglinAndShulkerAnimations = v);
        addBool(fixes, eb, "fixExperienceOrbJitter", cfg.fixExperienceOrbJitter, true, v -> cfg.fixExperienceOrbJitter = v);
        addBool(fixes, eb, "smoothSquidMovement", cfg.smoothSquidMovement, true, v -> cfg.smoothSquidMovement = v);

        ConfigCategory debug = builder.getOrCreateCategory(tr("debug"));
        addBool(debug, eb, "renderServerHitboxes", cfg.renderServerHitboxes, false, v -> cfg.renderServerHitboxes = v);

        return builder.build();
    }

    private static void addBool(ConfigCategory cat, ConfigEntryBuilder eb, String key,
                                boolean value, boolean def, Consumer<Boolean> setter) {
        cat.addEntry(eb.startBooleanToggle(tr(key), value)
                .setDefaultValue(def)
                .setTooltip(tip(key))
                .setSaveConsumer(setter)
                .build());
    }

    private static Component tr(String key) {
        return Component.translatable("solosync.configuration." + key);
    }

    private static Component tip(String key) {
        return Component.translatable("solosync.configuration." + key + ".tooltip");
    }
}
