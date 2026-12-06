package io.github.speechlessmanbilibili.solosync.forge;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * SoloSync 1.20.1 的 Forge 原生 TOML 配置定义与双向同步桥接器。
 */
public final class SoloSyncForgeConfig {

    /** 恶魂蓄力膨胀样式枚举 */
    public enum GhastSwellStyle {
        CLASSIC_ENHANCED(SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED),
        PULSING(SoloSyncConstants.GHAST_STYLE_PULSING);

        private final String configValue;

        GhastSwellStyle(String configValue) {
            this.configValue = configValue;
        }

        public String getConfigValue() {
            return configValue;
        }

        public static GhastSwellStyle fromString(String value) {
            return SoloSyncConstants.GHAST_STYLE_PULSING.equals(value) ? PULSING : CLASSIC_ENHANCED;
        }
    }

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.BooleanValue TICK_LOCKSTEP;
    private static final ForgeConfigSpec.BooleanValue UNLOCK_ON_SERVER_LAG;
    private static final ForgeConfigSpec.DoubleValue LOCKSTEP_RECOVERY_SECONDS;
    private static final ForgeConfigSpec.BooleanValue SYNC_ENTITY_POSITIONS_EVERY_TICK;
    private static final ForgeConfigSpec.BooleanValue ZERO_TICK_ENTITY_SYNC;
    private static final ForgeConfigSpec.BooleanValue VEHICLE_ZERO_EXTRA_LERP;
    private static final ForgeConfigSpec.BooleanValue FIX_ENTITY_SPAWN_PHASE;
    private static final ForgeConfigSpec.BooleanValue SMOOTH_FALLING_BLOCK_LANDING;
    private static final ForgeConfigSpec.LongValue FALLING_BLOCK_MAX_HOLD_MS;
    private static final ForgeConfigSpec.BooleanValue RECOMPUTE_PARTIAL_TICK_AFTER_CLIENT_TICK;

    private static final ForgeConfigSpec.BooleanValue SMOOTH_MOB_BODY_ROTATION;
    private static final ForgeConfigSpec.DoubleValue MOB_BODY_EASE_FACTOR;
    private static final ForgeConfigSpec.BooleanValue MOB_YAW_FOLLOWS_BODY;
    private static final ForgeConfigSpec.DoubleValue MOB_YAW_FOLLOW_BODY_FACTOR;
    private static final ForgeConfigSpec.BooleanValue SMOOTH_MOB_HEAD_ROTATION;
    private static final ForgeConfigSpec.DoubleValue MOB_HEAD_SLOW_ZONE_DEGREES;
    private static final ForgeConfigSpec.BooleanValue GHAST_CHARGE_SWELL_ANIMATION;
    private static final ForgeConfigSpec.EnumValue<GhastSwellStyle> GHAST_SWELL_STYLE;
    private static final ForgeConfigSpec.BooleanValue GHAST_FIREBALL_MOUTH_SPAWN;
    private static final ForgeConfigSpec.BooleanValue FIX_WITHER_FAR_TARGET_YAW_JITTER;
    private static final ForgeConfigSpec.BooleanValue FIX_WITHER_MODEL_AND_HEADS;
    private static final ForgeConfigSpec.BooleanValue INTERPOLATE_SLIME_SQUISH;

    private static final ForgeConfigSpec.BooleanValue FIX_KNOCKBACK_SYNC_DELAY;
    private static final ForgeConfigSpec.BooleanValue FIX_RIDING_CAMERA_LAG_AND_BOAT_JITTER;
    private static final ForgeConfigSpec.BooleanValue SMOOTH_INVENTORY_ENTITY_PREVIEW;
    private static final ForgeConfigSpec.BooleanValue FIX_RAPID_INPUT_POSE_DOUBLE_BOUNCE;
    private static final ForgeConfigSpec.LongValue LOCAL_INPUT_GUARD_WINDOW_MS;
    private static final ForgeConfigSpec.BooleanValue FIX_MOVING_PROJECTILE_CLIENT_DEFLECTION;
    private static final ForgeConfigSpec.BooleanValue SMOOTH_HOGLIN_AND_SHULKER_ANIMATIONS;
    private static final ForgeConfigSpec.BooleanValue SMOOTH_SQUID_MOVEMENT;

    private static final ForgeConfigSpec.BooleanValue RENDER_SERVER_HITBOXES;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.translation("solosync.configuration.sync").push("sync");
        TICK_LOCKSTEP = builder.translation("solosync.configuration.tickLockstep")
                .define("tickLockstep", true);
        UNLOCK_ON_SERVER_LAG = builder.translation("solosync.configuration.unlockOnServerLag")
                .define("unlockOnServerLag", true);
        LOCKSTEP_RECOVERY_SECONDS = builder.translation("solosync.configuration.lockstepRecoverySeconds")
                .defineInRange("lockstepRecoverySeconds", SoloSyncConstants.DEFAULT_LOCKSTEP_RECOVERY_SECONDS, 0.5, 30.0);
        SYNC_ENTITY_POSITIONS_EVERY_TICK = builder.translation("solosync.configuration.syncEntityPositionsEveryTick")
                .define("syncEntityPositionsEveryTick", true);
        ZERO_TICK_ENTITY_SYNC = builder.translation("solosync.configuration.zeroTickEntitySync")
                .define("zeroTickEntitySync", true);
        VEHICLE_ZERO_EXTRA_LERP = builder.translation("solosync.configuration.vehicleZeroExtraLerp")
                .define("vehicleZeroExtraLerp", true);
        FIX_ENTITY_SPAWN_PHASE = builder.translation("solosync.configuration.fixEntitySpawnPhase")
                .define("fixEntitySpawnPhase", true);
        SMOOTH_FALLING_BLOCK_LANDING = builder.translation("solosync.configuration.smoothFallingBlockLanding")
                .define("smoothFallingBlockLanding", true);
        FALLING_BLOCK_MAX_HOLD_MS = builder.translation("solosync.configuration.fallingBlockMaxHoldMs")
                .defineInRange("fallingBlockMaxHoldMs", SoloSyncConstants.DEFAULT_FALLING_BLOCK_MAX_HOLD_MS, 50L, 2000L);
        RECOMPUTE_PARTIAL_TICK_AFTER_CLIENT_TICK = builder.translation("solosync.configuration.recomputePartialTickAfterClientTick")
                .define("recomputePartialTickAfterClientTick", true);
        builder.pop();

        builder.translation("solosync.configuration.mobAnimation").push("mobAnimation");
        SMOOTH_MOB_BODY_ROTATION = builder.translation("solosync.configuration.smoothMobBodyRotation")
                .define("smoothMobBodyRotation", true);
        MOB_BODY_EASE_FACTOR = builder.translation("solosync.configuration.mobBodyEaseFactor")
                .defineInRange("mobBodyEaseFactor", 0.25, 0.05, 1.0);
        MOB_YAW_FOLLOWS_BODY = builder.translation("solosync.configuration.mobYawFollowsBody")
                .define("mobYawFollowsBody", false);
        MOB_YAW_FOLLOW_BODY_FACTOR = builder.translation("solosync.configuration.mobYawFollowBodyFactor")
                .defineInRange("mobYawFollowBodyFactor", 0.12, 0.02, 0.5);
        SMOOTH_MOB_HEAD_ROTATION = builder.translation("solosync.configuration.smoothMobHeadRotation")
                .define("smoothMobHeadRotation", true);
        MOB_HEAD_SLOW_ZONE_DEGREES = builder.translation("solosync.configuration.mobHeadSlowZoneDegrees")
                .defineInRange("mobHeadSlowZoneDegrees", 20.0, 5.0, 90.0);
        GHAST_CHARGE_SWELL_ANIMATION = builder.translation("solosync.configuration.ghastChargeSwellAnimation")
                .define("ghastChargeSwellAnimation", true);
        GHAST_SWELL_STYLE = builder.translation("solosync.configuration.ghastSwellStyle")
                .defineEnum("ghastSwellStyle", GhastSwellStyle.CLASSIC_ENHANCED);
        GHAST_FIREBALL_MOUTH_SPAWN = builder.translation("solosync.configuration.ghastFireballMouthSpawn")
                .define("ghastFireballMouthSpawn", true);
        FIX_WITHER_FAR_TARGET_YAW_JITTER = builder.translation("solosync.configuration.fixWitherFarTargetYawJitter")
                .define("fixWitherFarTargetYawJitter", true);
        FIX_WITHER_MODEL_AND_HEADS = builder.translation("solosync.configuration.fixWitherModelAndHeads")
                .define("fixWitherModelAndHeads", true);
        INTERPOLATE_SLIME_SQUISH = builder.translation("solosync.configuration.interpolateSlimeSquish")
                .define("interpolateSlimeSquish", true);
        builder.pop();

        builder.translation("solosync.configuration.vanillaFixes").push("vanillaFixes");
        FIX_KNOCKBACK_SYNC_DELAY = builder.translation("solosync.configuration.fixKnockbackSyncDelay")
                .define("fixKnockbackSyncDelay", true);
        FIX_RIDING_CAMERA_LAG_AND_BOAT_JITTER = builder.translation("solosync.configuration.fixRidingCameraLagAndBoatJitter")
                .define("fixRidingCameraLagAndBoatJitter", true);
        SMOOTH_INVENTORY_ENTITY_PREVIEW = builder.translation("solosync.configuration.smoothInventoryEntityPreview")
                .define("smoothInventoryEntityPreview", true);
        FIX_RAPID_INPUT_POSE_DOUBLE_BOUNCE = builder.translation("solosync.configuration.fixRapidInputPoseDoubleBounce")
                .define("fixRapidInputPoseDoubleBounce", true);
        LOCAL_INPUT_GUARD_WINDOW_MS = builder.translation("solosync.configuration.localInputGuardWindowMs")
                .defineInRange("localInputGuardWindowMs",
                        SoloSyncConstants.DEFAULT_LOCAL_INPUT_GUARD_WINDOW_MS,
                        SoloSyncConstants.MIN_LOCAL_INPUT_GUARD_WINDOW_MS,
                        SoloSyncConstants.MAX_LOCAL_INPUT_GUARD_WINDOW_MS);
        FIX_MOVING_PROJECTILE_CLIENT_DEFLECTION = builder.translation("solosync.configuration.fixMovingProjectileClientDeflection")
                .define("fixMovingProjectileClientDeflection", true);
        SMOOTH_HOGLIN_AND_SHULKER_ANIMATIONS = builder.translation("solosync.configuration.smoothHoglinAndShulkerAnimations")
                .define("smoothHoglinAndShulkerAnimations", true);
        SMOOTH_SQUID_MOVEMENT = builder.translation("solosync.configuration.smoothSquidMovement")
                .define("smoothSquidMovement", true);
        builder.pop();

        builder.translation("solosync.configuration.debug").push("debug");
        RENDER_SERVER_HITBOXES = builder.translation("solosync.configuration.renderServerHitboxes")
                .define("renderServerHitboxes", false);
        builder.pop();

        SPEC = builder.build();
    }

    private SoloSyncForgeConfig() {
    }

    /**
     * 将 Forge TOML 配置值同步写入核心 SoloSyncConfig。
     */
    public static void syncToCore() {
        SoloSyncConfig cfg = new SoloSyncConfig();
        cfg.tickLockstep = TICK_LOCKSTEP.get();
        cfg.unlockOnServerLag = UNLOCK_ON_SERVER_LAG.get();
        cfg.lockstepRecoverySeconds = LOCKSTEP_RECOVERY_SECONDS.get();
        cfg.syncEntityPositionsEveryTick = SYNC_ENTITY_POSITIONS_EVERY_TICK.get();
        cfg.zeroTickEntitySync = ZERO_TICK_ENTITY_SYNC.get();
        cfg.vehicleZeroExtraLerp = VEHICLE_ZERO_EXTRA_LERP.get();
        cfg.fixEntitySpawnPhase = FIX_ENTITY_SPAWN_PHASE.get();
        cfg.smoothFallingBlockLanding = SMOOTH_FALLING_BLOCK_LANDING.get();
        cfg.fallingBlockMaxHoldMs = FALLING_BLOCK_MAX_HOLD_MS.get();
        cfg.recomputePartialTickAfterClientTick = RECOMPUTE_PARTIAL_TICK_AFTER_CLIENT_TICK.get();

        cfg.smoothMobBodyRotation = SMOOTH_MOB_BODY_ROTATION.get();
        cfg.mobBodyEaseFactor = MOB_BODY_EASE_FACTOR.get().floatValue();
        cfg.mobYawFollowsBody = MOB_YAW_FOLLOWS_BODY.get();
        cfg.mobYawFollowBodyFactor = MOB_YAW_FOLLOW_BODY_FACTOR.get().floatValue();
        cfg.smoothMobHeadRotation = SMOOTH_MOB_HEAD_ROTATION.get();
        cfg.mobHeadSlowZoneDegrees = MOB_HEAD_SLOW_ZONE_DEGREES.get().floatValue();
        cfg.ghastChargeSwellAnimation = GHAST_CHARGE_SWELL_ANIMATION.get();
        cfg.ghastSwellStyle = GHAST_SWELL_STYLE.get().getConfigValue();
        cfg.ghastFireballMouthSpawn = GHAST_FIREBALL_MOUTH_SPAWN.get();
        cfg.fixWitherFarTargetYawJitter = FIX_WITHER_FAR_TARGET_YAW_JITTER.get();
        cfg.fixWitherModelAndHeads = FIX_WITHER_MODEL_AND_HEADS.get();
        cfg.interpolateSlimeSquish = INTERPOLATE_SLIME_SQUISH.get();

        cfg.fixKnockbackSyncDelay = FIX_KNOCKBACK_SYNC_DELAY.get();
        cfg.fixRidingCameraLagAndBoatJitter = FIX_RIDING_CAMERA_LAG_AND_BOAT_JITTER.get();
        cfg.smoothInventoryEntityPreview = SMOOTH_INVENTORY_ENTITY_PREVIEW.get();
        cfg.fixRapidInputPoseDoubleBounce = FIX_RAPID_INPUT_POSE_DOUBLE_BOUNCE.get();
        cfg.localInputGuardWindowMs = LOCAL_INPUT_GUARD_WINDOW_MS.get();
        cfg.fixMovingProjectileClientDeflection = FIX_MOVING_PROJECTILE_CLIENT_DEFLECTION.get();
        cfg.smoothHoglinAndShulkerAnimations = SMOOTH_HOGLIN_AND_SHULKER_ANIMATIONS.get();
        cfg.smoothSquidMovement = SMOOTH_SQUID_MOVEMENT.get();

        cfg.renderServerHitboxes = RENDER_SERVER_HITBOXES.get();
        SoloSyncConfig.applyRuntimeValues(cfg);
    }

    /**
     * 当游戏内配置界面保存修改时，将核心 SoloSyncConfig 写回 Forge TOML 文件并持久化。
     */
    public static void writeFromCoreAndSave() {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        cfg.sanitize();
        if (!SPEC.isLoaded()) {
            return;
        }
        TICK_LOCKSTEP.set(cfg.tickLockstep);
        UNLOCK_ON_SERVER_LAG.set(cfg.unlockOnServerLag);
        LOCKSTEP_RECOVERY_SECONDS.set(cfg.lockstepRecoverySeconds);
        SYNC_ENTITY_POSITIONS_EVERY_TICK.set(cfg.syncEntityPositionsEveryTick);
        ZERO_TICK_ENTITY_SYNC.set(cfg.zeroTickEntitySync);
        VEHICLE_ZERO_EXTRA_LERP.set(cfg.vehicleZeroExtraLerp);
        FIX_ENTITY_SPAWN_PHASE.set(cfg.fixEntitySpawnPhase);
        SMOOTH_FALLING_BLOCK_LANDING.set(cfg.smoothFallingBlockLanding);
        FALLING_BLOCK_MAX_HOLD_MS.set(cfg.fallingBlockMaxHoldMs);
        RECOMPUTE_PARTIAL_TICK_AFTER_CLIENT_TICK.set(cfg.recomputePartialTickAfterClientTick);

        SMOOTH_MOB_BODY_ROTATION.set(cfg.smoothMobBodyRotation);
        MOB_BODY_EASE_FACTOR.set((double) cfg.mobBodyEaseFactor);
        MOB_YAW_FOLLOWS_BODY.set(cfg.mobYawFollowsBody);
        MOB_YAW_FOLLOW_BODY_FACTOR.set((double) cfg.mobYawFollowBodyFactor);
        SMOOTH_MOB_HEAD_ROTATION.set(cfg.smoothMobHeadRotation);
        MOB_HEAD_SLOW_ZONE_DEGREES.set((double) cfg.mobHeadSlowZoneDegrees);
        GHAST_CHARGE_SWELL_ANIMATION.set(cfg.ghastChargeSwellAnimation);
        GHAST_SWELL_STYLE.set(GhastSwellStyle.fromString(cfg.ghastSwellStyle));
        GHAST_FIREBALL_MOUTH_SPAWN.set(cfg.ghastFireballMouthSpawn);
        FIX_WITHER_FAR_TARGET_YAW_JITTER.set(cfg.fixWitherFarTargetYawJitter);
        FIX_WITHER_MODEL_AND_HEADS.set(cfg.fixWitherModelAndHeads);
        INTERPOLATE_SLIME_SQUISH.set(cfg.interpolateSlimeSquish);

        FIX_KNOCKBACK_SYNC_DELAY.set(cfg.fixKnockbackSyncDelay);
        FIX_RIDING_CAMERA_LAG_AND_BOAT_JITTER.set(cfg.fixRidingCameraLagAndBoatJitter);
        SMOOTH_INVENTORY_ENTITY_PREVIEW.set(cfg.smoothInventoryEntityPreview);
        FIX_RAPID_INPUT_POSE_DOUBLE_BOUNCE.set(cfg.fixRapidInputPoseDoubleBounce);
        LOCAL_INPUT_GUARD_WINDOW_MS.set(cfg.localInputGuardWindowMs);
        FIX_MOVING_PROJECTILE_CLIENT_DEFLECTION.set(cfg.fixMovingProjectileClientDeflection);
        SMOOTH_HOGLIN_AND_SHULKER_ANIMATIONS.set(cfg.smoothHoglinAndShulkerAnimations);
        SMOOTH_SQUID_MOVEMENT.set(cfg.smoothSquidMovement);

        RENDER_SERVER_HITBOXES.set(cfg.renderServerHitboxes);
        SPEC.save();
    }
}
