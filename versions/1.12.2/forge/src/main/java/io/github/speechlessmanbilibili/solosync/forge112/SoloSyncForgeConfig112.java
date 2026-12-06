package io.github.speechlessmanbilibili.solosync.forge112;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import java.io.File;
import java.util.Arrays;
import java.util.List;

/**
 * SoloSync 1.12.2 原生 Forge Configuration（solosync.cfg）管理与双向同步桥接器。
 */
public final class SoloSyncForgeConfig112 {

    public static final String CAT_SYNC = "sync";
    public static final String CAT_MOB = "mobAnimation";
    public static final String CAT_VANILLA_FIXES = "vanillaFixes";
    public static final String CAT_DEBUG = "debug";

    private static final String[] GHAST_STYLES = {
            SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED,
            SoloSyncConstants.GHAST_STYLE_PULSING
    };

    private static Configuration config;

    private SoloSyncForgeConfig112() {
    }

    public static void init(File configFile) {
        if (config == null) {
            config = new Configuration(configFile);
        }
        config.load();
        syncFromMemoryAndSave();
    }

    public static Configuration getConfiguration() {
        return config;
    }

    public static List<String> getCategoryNames() {
        return Arrays.asList(CAT_SYNC, CAT_MOB, CAT_VANILLA_FIXES, CAT_DEBUG);
    }

    /**
     * 将当前内存中的 Forge Configuration 配置项同步写入核心 SoloSyncConfig，并在有变更时持久化到 solosync.cfg。
     * 注意此处不得调用 config.load()，以免将 GuiConfig 刚提交到内存 Property 的新值用磁盘旧值覆盖。
     */
    public static void syncFromMemoryAndSave() {
        if (config == null) {
            return;
        }
        syncCategoryMetadata(CAT_SYNC, "solosync.configuration.sync");
        syncCategoryMetadata(CAT_MOB, "solosync.configuration.mobAnimation");
        syncCategoryMetadata(CAT_VANILLA_FIXES, "solosync.configuration.vanillaFixes");
        syncCategoryMetadata(CAT_DEBUG, "solosync.configuration.debug");

        SoloSyncConfig cfg = new SoloSyncConfig();

        cfg.tickLockstep = getBool(CAT_SYNC, "tickLockstep", true);
        cfg.unlockOnServerLag = getBool(CAT_SYNC, "unlockOnServerLag", true);
        cfg.lockstepRecoverySeconds = getDouble(CAT_SYNC, "lockstepRecoverySeconds",
                SoloSyncConstants.DEFAULT_LOCKSTEP_RECOVERY_SECONDS, 0.5, 30.0);
        cfg.syncEntityPositionsEveryTick = getBool(CAT_SYNC, "syncEntityPositionsEveryTick", true);
        cfg.zeroTickEntitySync = getBool(CAT_SYNC, "zeroTickEntitySync", true);
        cfg.vehicleZeroExtraLerp = getBool(CAT_SYNC, "vehicleZeroExtraLerp", true);
        cfg.fixEntitySpawnPhase = getBool(CAT_SYNC, "fixEntitySpawnPhase", true);
        cfg.smoothFallingBlockLanding = getBool(CAT_SYNC, "smoothFallingBlockLanding", true);
        cfg.fallingBlockMaxHoldMs = getInt(CAT_SYNC, "fallingBlockMaxHoldMs",
                (int) SoloSyncConstants.DEFAULT_FALLING_BLOCK_MAX_HOLD_MS, 50, 2000);
        cfg.recomputePartialTickAfterClientTick = getBool(CAT_SYNC, "recomputePartialTickAfterClientTick", true);

        cfg.smoothMobBodyRotation = getBool(CAT_MOB, "smoothMobBodyRotation", true);
        cfg.mobBodyEaseFactor = (float) getDouble(CAT_MOB, "mobBodyEaseFactor", 0.25, 0.05, 1.0);
        cfg.mobYawFollowsBody = getBool(CAT_MOB, "mobYawFollowsBody", false);
        cfg.mobYawFollowBodyFactor = (float) getDouble(CAT_MOB, "mobYawFollowBodyFactor", 0.12, 0.02, 0.5);
        cfg.smoothMobHeadRotation = getBool(CAT_MOB, "smoothMobHeadRotation", true);
        cfg.mobHeadSlowZoneDegrees = (float) getDouble(CAT_MOB, "mobHeadSlowZoneDegrees", 20.0, 5.0, 90.0);
        cfg.ghastChargeSwellAnimation = getBool(CAT_MOB, "ghastChargeSwellAnimation", true);
        cfg.ghastSwellStyle = getStringChoice(CAT_MOB, "ghastSwellStyle",
                SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED, GHAST_STYLES);
        cfg.ghastFireballMouthSpawn = getBool(CAT_MOB, "ghastFireballMouthSpawn", true);
        cfg.fixWitherFarTargetYawJitter = getBool(CAT_MOB, "fixWitherFarTargetYawJitter", true);
        cfg.fixWitherModelAndHeads = getBool(CAT_MOB, "fixWitherModelAndHeads", true);
        cfg.interpolateSlimeSquish = getBool(CAT_MOB, "interpolateSlimeSquish", true);

        cfg.fixKnockbackSyncDelay = getBool(CAT_VANILLA_FIXES, "fixKnockbackSyncDelay", true);
        cfg.fixRidingCameraLagAndBoatJitter = getBool(CAT_VANILLA_FIXES, "fixRidingCameraLagAndBoatJitter", true);
        cfg.smoothInventoryEntityPreview = getBool(CAT_VANILLA_FIXES, "smoothInventoryEntityPreview", true);
        cfg.fixRapidInputPoseDoubleBounce = getBool(CAT_VANILLA_FIXES, "fixRapidInputPoseDoubleBounce", true);
        cfg.localInputGuardWindowMs = getInt(CAT_VANILLA_FIXES, "localInputGuardWindowMs",
                (int) SoloSyncConstants.DEFAULT_LOCAL_INPUT_GUARD_WINDOW_MS,
                (int) SoloSyncConstants.MIN_LOCAL_INPUT_GUARD_WINDOW_MS,
                (int) SoloSyncConstants.MAX_LOCAL_INPUT_GUARD_WINDOW_MS);
        cfg.fixMovingProjectileClientDeflection = getBool(CAT_VANILLA_FIXES, "fixMovingProjectileClientDeflection", true);
        cfg.smoothHoglinAndShulkerAnimations = getBool(CAT_VANILLA_FIXES, "smoothHoglinAndShulkerAnimations", true);
        cfg.smoothSquidMovement = getBool(CAT_VANILLA_FIXES, "smoothSquidMovement", true);

        cfg.renderServerHitboxes = getBool(CAT_DEBUG, "renderServerHitboxes", false);

        if (config.hasChanged()) {
            config.save();
        }
        SoloSyncConfig.applyRuntimeValues(cfg);
    }

    private static void syncCategoryMetadata(String categoryName, String langKey) {
        ConfigCategory category = config.getCategory(categoryName);
        category.setLanguageKey(langKey);
    }

    private static boolean getBool(String category, String key, boolean defaultVal) {
        Property prop = config.get(category, key, defaultVal);
        prop.setLanguageKey("solosync.configuration." + key);
        return prop.getBoolean(defaultVal);
    }

    private static int getInt(String category, String key, int defaultVal, int min, int max) {
        Property prop = config.get(category, key, defaultVal);
        prop.setMinValue(min);
        prop.setMaxValue(max);
        prop.setLanguageKey("solosync.configuration." + key);
        return prop.getInt(defaultVal);
    }

    private static double getDouble(String category, String key, double defaultVal, double min, double max) {
        Property prop = config.get(category, key, defaultVal);
        prop.setMinValue(min);
        prop.setMaxValue(max);
        prop.setLanguageKey("solosync.configuration." + key);
        return prop.getDouble(defaultVal);
    }

    private static String getStringChoice(String category, String key, String defaultVal, String[] validValues) {
        Property prop = config.get(category, key, defaultVal, "", validValues);
        prop.setLanguageKey("solosync.configuration." + key);
        return prop.getString();
    }
}
