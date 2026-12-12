/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * SoloSync 声明式配置元数据目录。
 *
 * <p>作为跨 7 个 Minecraft 版本与全部加载器配置界面（原生兜底页、YACL、Cloth Config、Forge 与 NeoForge）的唯一配置定义源，
 * 统一维护每个配置项的分组、适用版本位掩码、默认值、数值范围、步长、循环按钮预设及读写访问器，
 * 同时直接驱动 {@link SoloSyncConfig#copy()} 与 {@link SoloSyncConfig#sanitize()}，从结构上杜绝配置项遗漏或范围漂移。
 */
public final class SoloSyncConfigSchema {

    /** Minecraft 1.12.2 版本位掩码 */
    public static final int MC_1_12_2 = 1 << 0;

    /** Minecraft 1.16.5 版本位掩码 */
    public static final int MC_1_16_5 = 1 << 1;

    /** Minecraft 1.20.1 版本位掩码 */
    public static final int MC_1_20_1 = 1 << 2;

    /** Minecraft 1.21.1 版本位掩码 */
    public static final int MC_1_21_1 = 1 << 3;

    /** Minecraft 26.1.2 版本位掩码 */
    public static final int MC_26_1_2 = 1 << 4;

    /** Minecraft 26.3 版本位掩码 */
    public static final int MC_26_3 = 1 << 5;

    /** Minecraft 26.4 版本位掩码 */
    public static final int MC_26_4 = 1 << 6;

    /** 全部 7 个支持版本合集 */
    public static final int ALL_VERSIONS = MC_1_12_2 | MC_1_16_5 | MC_1_20_1 | MC_1_21_1 | MC_26_1_2 | MC_26_3 | MC_26_4;

    /** 1.12.2 至 26.3 版本合集（26.4 原生已修的跨版本条目使用） */
    public static final int MC_1_12_2_TO_26_3 = MC_1_12_2 | MC_1_16_5 | MC_1_20_1 | MC_1_21_1 | MC_26_1_2 | MC_26_3;

    /** 1.16.5 至 26.3 版本合集（26.4 原生已内置服务端刻后实体追踪推送） */
    public static final int MC_1_16_5_TO_26_3 = MC_1_16_5 | MC_1_20_1 | MC_1_21_1 | MC_26_1_2 | MC_26_3;

    /** 1.16.5 至 26.4 版本合集 */
    public static final int MC_1_16_5_PLUS = MC_1_16_5 | MC_1_20_1 | MC_1_21_1 | MC_26_1_2 | MC_26_3 | MC_26_4;

    /** 1.20.1 至 26.4 版本合集 */
    public static final int MC_1_20_1_PLUS = MC_1_20_1 | MC_1_21_1 | MC_26_1_2 | MC_26_3 | MC_26_4;

    /** 1.12.2 至 26.1.2 版本合集 */
    public static final int MC_1_12_2_TO_26_1_2 = MC_1_12_2 | MC_1_16_5 | MC_1_20_1 | MC_1_21_1 | MC_26_1_2;

    /** 1.12.2 至 1.21.1 版本合集 */
    public static final int MC_1_12_2_TO_1_21_1 = MC_1_12_2 | MC_1_16_5 | MC_1_20_1 | MC_1_21_1;

    /** 1.12.2 至 1.20.1 版本合集 */
    public static final int MC_1_12_2_TO_1_20_1 = MC_1_12_2 | MC_1_16_5 | MC_1_20_1;

    /** 1.16.5 与 1.20.1 版本合集 */
    public static final int MC_1_16_5_AND_1_20_1 = MC_1_16_5 | MC_1_20_1;

    /** 26.1.2 与 26.3 版本合集 */
    public static final int MC_26_1_2_AND_26_3 = MC_26_1_2 | MC_26_3;

    /** 26.3 与 26.4 版本合集 */
    public static final int MC_26_3_PLUS = MC_26_3 | MC_26_4;

    /** 26.1.2 至 26.4 全 26.x 版本合集 */
    public static final int MC_26_X = MC_26_1_2 | MC_26_3 | MC_26_4;

    /** 配置分组定义，顺序同时决定配置页与配置文件中的展示顺序 */
    public enum Category {
        SYNC("sync"),
        MOB_ANIMATION("mobAnimation"),
        VANILLA_FIXES("vanillaFixes"),
        DEBUG("debug");

        public final String key;

        Category(String key) {
            this.key = key;
        }
    }

    /** 配置值类型 */
    public enum ValueType {
        BOOLEAN,
        DOUBLE,
        FLOAT,
        LONG,
        STRING_CHOICE
    }

    /** 兜底配置界面数值展示格式 */
    public enum DisplayFormat {
        PLAIN,
        SECONDS,
        MILLIS,
        BLOCKS,
        DECIMAL_2,
        DEGREES,
        TRANSLATED_CHOICE
    }

    /**
     * 单个配置项的声明式元数据基类。
     */
    public abstract static class OptionSpec<T> {
        public final String key;
        public final Category category;
        public final ValueType type;
        public final int versionMask;
        public final T defaultValue;
        public final DisplayFormat displayFormat;
        private final Function<SoloSyncConfig, T> getter;
        private final BiConsumer<SoloSyncConfig, T> setter;

        protected OptionSpec(String key, Category category, ValueType type, int versionMask, T defaultValue,
                             DisplayFormat displayFormat,
                             Function<SoloSyncConfig, T> getter, BiConsumer<SoloSyncConfig, T> setter) {
            this.key = key;
            this.category = category;
            this.type = type;
            this.versionMask = versionMask;
            this.defaultValue = defaultValue;
            this.displayFormat = displayFormat;
            this.getter = getter;
            this.setter = setter;
        }

        public boolean appliesTo(int versionFlag) {
            return (this.versionMask & versionFlag) != 0;
        }

        public T get(SoloSyncConfig cfg) {
            return this.getter.apply(cfg);
        }

        public void set(SoloSyncConfig cfg, T value) {
            this.setter.accept(cfg, value);
        }

        public void copy(SoloSyncConfig src, SoloSyncConfig dst) {
            this.setter.accept(dst, this.getter.apply(src));
        }

        public abstract void sanitize(SoloSyncConfig cfg);
    }

    /** 布尔开关配置项 */
    public static final class BoolOption extends OptionSpec<Boolean> {
        public BoolOption(String key, Category category, int versionMask, boolean defaultValue,
                          Function<SoloSyncConfig, Boolean> getter, BiConsumer<SoloSyncConfig, Boolean> setter) {
            super(key, category, ValueType.BOOLEAN, versionMask, defaultValue, DisplayFormat.PLAIN, getter, setter);
        }

        @Override
        public void sanitize(SoloSyncConfig cfg) {
            // 布尔值无需区间钳制
        }
    }

    /** 双精度浮点配置项 */
    public static final class DoubleOption extends OptionSpec<Double> {
        public final double min;
        public final double max;
        public final double step;
        public final List<Double> presets;

        public DoubleOption(String key, Category category, int versionMask,
                            double defaultValue, double min, double max, double step,
                            List<Double> presets, DisplayFormat displayFormat,
                            Function<SoloSyncConfig, Double> getter, BiConsumer<SoloSyncConfig, Double> setter) {
            super(key, category, ValueType.DOUBLE, versionMask, defaultValue, displayFormat, getter, setter);
            this.min = min;
            this.max = max;
            this.step = step;
            this.presets = Collections.unmodifiableList(new ArrayList<>(presets));
        }

        @Override
        public void sanitize(SoloSyncConfig cfg) {
            double v = get(cfg);
            if (Double.isNaN(v) || Double.isInfinite(v)) {
                v = defaultValue;
            }
            set(cfg, Math.max(min, Math.min(max, v)));
        }
    }

    /** 单精度浮点配置项 */
    public static final class FloatOption extends OptionSpec<Float> {
        public final float min;
        public final float max;
        public final float step;
        public final List<Float> presets;

        public FloatOption(String key, Category category, int versionMask,
                           float defaultValue, float min, float max, float step,
                           List<Float> presets, DisplayFormat displayFormat,
                           Function<SoloSyncConfig, Float> getter, BiConsumer<SoloSyncConfig, Float> setter) {
            super(key, category, ValueType.FLOAT, versionMask, defaultValue, displayFormat, getter, setter);
            this.min = min;
            this.max = max;
            this.step = step;
            this.presets = Collections.unmodifiableList(new ArrayList<>(presets));
        }

        @Override
        public void sanitize(SoloSyncConfig cfg) {
            float v = get(cfg);
            if (Float.isNaN(v) || Float.isInfinite(v)) {
                v = defaultValue;
            }
            set(cfg, Math.max(min, Math.min(max, v)));
        }
    }

    /** 长整型毫秒与计数配置项 */
    public static final class LongOption extends OptionSpec<Long> {
        public final long min;
        public final long max;
        public final long step;
        public final List<Long> presets;

        public LongOption(String key, Category category, int versionMask,
                          long defaultValue, long min, long max, long step,
                          List<Long> presets, DisplayFormat displayFormat,
                          Function<SoloSyncConfig, Long> getter, BiConsumer<SoloSyncConfig, Long> setter) {
            super(key, category, ValueType.LONG, versionMask, defaultValue, displayFormat, getter, setter);
            this.min = min;
            this.max = max;
            this.step = step;
            this.presets = Collections.unmodifiableList(new ArrayList<>(presets));
        }

        @Override
        public void sanitize(SoloSyncConfig cfg) {
            long v = get(cfg);
            if (v < min || v > max) {
                v = v <= 0L ? defaultValue : Math.max(min, Math.min(max, v));
                set(cfg, v);
            }
        }
    }

    /** 字符串枚举选项配置项 */
    public static final class ChoiceOption extends OptionSpec<String> {
        public final List<String> choices;

        public ChoiceOption(String key, Category category, int versionMask,
                            String defaultValue, List<String> choices,
                            Function<SoloSyncConfig, String> getter, BiConsumer<SoloSyncConfig, String> setter) {
            super(key, category, ValueType.STRING_CHOICE, versionMask, defaultValue,
                    DisplayFormat.TRANSLATED_CHOICE, getter, setter);
            this.choices = Collections.unmodifiableList(new ArrayList<>(choices));
        }

        @Override
        public void sanitize(SoloSyncConfig cfg) {
            String v = get(cfg);
            if (v == null || !choices.contains(v)) {
                set(cfg, defaultValue);
            }
        }
    }

    private static final List<OptionSpec<?>> ALL_OPTIONS;

    static {
        List<OptionSpec<?>> list = new ArrayList<>();

        // === sync 分组 ===
        list.add(new BoolOption("tickLockstep", Category.SYNC, ALL_VERSIONS, true,
                c -> c.tickLockstep, (c, v) -> c.tickLockstep = v));
        list.add(new BoolOption("unlockOnServerLag", Category.SYNC, ALL_VERSIONS, true,
                c -> c.unlockOnServerLag, (c, v) -> c.unlockOnServerLag = v));
        list.add(new DoubleOption("lockstepRecoverySeconds", Category.SYNC, ALL_VERSIONS,
                SoloSyncConstants.DEFAULT_LOCKSTEP_RECOVERY_SECONDS, 0.5, 30.0, 0.5,
                Arrays.asList(0.5, 1.0, 2.0, 3.0, 5.0, 10.0, 15.0, 30.0), DisplayFormat.SECONDS,
                c -> c.lockstepRecoverySeconds, (c, v) -> c.lockstepRecoverySeconds = v));
        list.add(new BoolOption("nanosecondPhaseLockedTimer", Category.SYNC, ALL_VERSIONS, true,
                c -> c.nanosecondPhaseLockedTimer, (c, v) -> c.nanosecondPhaseLockedTimer = v));
        list.add(new BoolOption("lowLatencyLeadInput", Category.SYNC, ALL_VERSIONS, true,
                c -> c.lowLatencyLeadInput, (c, v) -> c.lowLatencyLeadInput = v));
        list.add(new BoolOption("syncEntityPositionsEveryTick", Category.SYNC, ALL_VERSIONS, true,
                c -> c.syncEntityPositionsEveryTick, (c, v) -> c.syncEntityPositionsEveryTick = v));
        list.add(new BoolOption("entitySyncLod", Category.SYNC, ALL_VERSIONS, true,
                c -> c.entitySyncLod, (c, v) -> c.entitySyncLod = v));
        list.add(new LongOption("entitySyncLodDensityBudget", Category.SYNC, ALL_VERSIONS,
                SoloSyncConstants.DEFAULT_ENTITY_SYNC_LOD_DENSITY_BUDGET,
                SoloSyncConstants.MIN_ENTITY_SYNC_LOD_DENSITY_BUDGET,
                SoloSyncConstants.MAX_ENTITY_SYNC_LOD_DENSITY_BUDGET, 10L,
                Arrays.asList(20L, 40L, 60L, 80L, 100L, 150L, 200L, 300L, 500L), DisplayFormat.PLAIN,
                c -> c.entitySyncLodDensityBudget, (c, v) -> c.entitySyncLodDensityBudget = v));
        list.add(new BoolOption("deferEntitySyncAfterTick", Category.SYNC, MC_1_16_5_TO_26_3, true,
                c -> c.deferEntitySyncAfterTick, (c, v) -> c.deferEntitySyncAfterTick = v));
        list.add(new BoolOption("zeroTickEntitySync", Category.SYNC, ALL_VERSIONS, true,
                c -> c.zeroTickEntitySync, (c, v) -> c.zeroTickEntitySync = v));
        list.add(new BoolOption("vehicleZeroExtraLerp", Category.SYNC, ALL_VERSIONS, true,
                c -> c.vehicleZeroExtraLerp, (c, v) -> c.vehicleZeroExtraLerp = v));
        list.add(new BoolOption("fixEntitySpawnPhase", Category.SYNC, ALL_VERSIONS, true,
                c -> c.fixEntitySpawnPhase, (c, v) -> c.fixEntitySpawnPhase = v));
        list.add(new BoolOption("smoothFallingBlockLanding", Category.SYNC, ALL_VERSIONS, true,
                c -> c.smoothFallingBlockLanding, (c, v) -> c.smoothFallingBlockLanding = v));
        list.add(new LongOption("fallingBlockMaxHoldMs", Category.SYNC, ALL_VERSIONS,
                SoloSyncConstants.DEFAULT_FALLING_BLOCK_MAX_HOLD_MS, 50L, 2000L, 10L,
                Arrays.asList(50L, 100L, 150L, 250L, 400L, 750L, 1000L, 2000L), DisplayFormat.MILLIS,
                c -> c.fallingBlockMaxHoldMs, (c, v) -> c.fallingBlockMaxHoldMs = v));
        list.add(new BoolOption("recomputePartialTickAfterClientTick", Category.SYNC, ALL_VERSIONS, true,
                c -> c.recomputePartialTickAfterClientTick, (c, v) -> c.recomputePartialTickAfterClientTick = v));

        // === mobAnimation 分组 ===
        list.add(new BoolOption("smoothMobBodyRotation", Category.MOB_ANIMATION, ALL_VERSIONS, true,
                c -> c.smoothMobBodyRotation, (c, v) -> c.smoothMobBodyRotation = v));
        list.add(new FloatOption("mobBodyEaseFactor", Category.MOB_ANIMATION, ALL_VERSIONS,
                0.25f, 0.05f, 1.0f, 0.01f,
                Arrays.asList(0.05f, 0.10f, 0.15f, 0.20f, 0.25f, 0.35f, 0.50f, 0.75f, 1.00f), DisplayFormat.DECIMAL_2,
                c -> c.mobBodyEaseFactor, (c, v) -> c.mobBodyEaseFactor = v));
        list.add(new BoolOption("mobYawFollowsBody", Category.MOB_ANIMATION, ALL_VERSIONS, false,
                c -> c.mobYawFollowsBody, (c, v) -> c.mobYawFollowsBody = v));
        list.add(new FloatOption("mobYawFollowBodyFactor", Category.MOB_ANIMATION, ALL_VERSIONS,
                0.12f, 0.02f, 0.5f, 0.01f,
                Arrays.asList(0.02f, 0.05f, 0.08f, 0.12f, 0.18f, 0.25f, 0.35f, 0.50f), DisplayFormat.DECIMAL_2,
                c -> c.mobYawFollowBodyFactor, (c, v) -> c.mobYawFollowBodyFactor = v));
        list.add(new BoolOption("smoothMobHeadRotation", Category.MOB_ANIMATION, ALL_VERSIONS, true,
                c -> c.smoothMobHeadRotation, (c, v) -> c.smoothMobHeadRotation = v));
        list.add(new FloatOption("mobHeadSlowZoneDegrees", Category.MOB_ANIMATION, ALL_VERSIONS,
                20.0f, 5.0f, 90.0f, 1.0f,
                Arrays.asList(5.0f, 10.0f, 15.0f, 20.0f, 30.0f, 45.0f, 60.0f, 90.0f), DisplayFormat.DEGREES,
                c -> c.mobHeadSlowZoneDegrees, (c, v) -> c.mobHeadSlowZoneDegrees = v));
        list.add(new BoolOption("ghastChargeSwellAnimation", Category.MOB_ANIMATION, ALL_VERSIONS, true,
                c -> c.ghastChargeSwellAnimation, (c, v) -> c.ghastChargeSwellAnimation = v));
        list.add(new ChoiceOption("ghastSwellStyle", Category.MOB_ANIMATION, ALL_VERSIONS,
                SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED,
                Arrays.asList(SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED, SoloSyncConstants.GHAST_STYLE_PULSING),
                c -> c.ghastSwellStyle, (c, v) -> c.ghastSwellStyle = v));
        list.add(new BoolOption("ghastFireballMouthSpawn", Category.MOB_ANIMATION, ALL_VERSIONS, true,
                c -> c.ghastFireballMouthSpawn, (c, v) -> c.ghastFireballMouthSpawn = v));
        list.add(new BoolOption("smoothGhastFlightAcceleration", Category.MOB_ANIMATION, MC_1_16_5_PLUS, true,
                c -> c.smoothGhastFlightAcceleration, (c, v) -> c.smoothGhastFlightAcceleration = v));
        list.add(new BoolOption("smoothGoatRammingAnimation", Category.MOB_ANIMATION, MC_1_20_1_PLUS, true,
                c -> c.smoothGoatRammingAnimation, (c, v) -> c.smoothGoatRammingAnimation = v));
        list.add(new BoolOption("fixWitherFarTargetYawJitter", Category.MOB_ANIMATION, ALL_VERSIONS, true,
                c -> c.fixWitherFarTargetYawJitter, (c, v) -> c.fixWitherFarTargetYawJitter = v));
        list.add(new BoolOption("fixWitherModelAndHeads", Category.MOB_ANIMATION, ALL_VERSIONS, true,
                c -> c.fixWitherModelAndHeads, (c, v) -> c.fixWitherModelAndHeads = v));
        list.add(new BoolOption("interpolateSlimeSquish", Category.MOB_ANIMATION, MC_1_12_2_TO_1_21_1, true,
                c -> c.interpolateSlimeSquish, (c, v) -> c.interpolateSlimeSquish = v));

        // === vanillaFixes 分组 ===
        list.add(new BoolOption("fixKnockbackSyncDelay", Category.VANILLA_FIXES, MC_1_12_2_TO_26_3, true,
                c -> c.fixKnockbackSyncDelay, (c, v) -> c.fixKnockbackSyncDelay = v));
        list.add(new BoolOption("fixRidingCameraLagAndBoatJitter", Category.VANILLA_FIXES, MC_1_12_2_TO_26_1_2, true,
                c -> c.fixRidingCameraLagAndBoatJitter, (c, v) -> c.fixRidingCameraLagAndBoatJitter = v));
        list.add(new BoolOption("fix263StepInterpolationStutter", Category.VANILLA_FIXES, MC_26_3, true,
                c -> c.fix263StepInterpolationStutter, (c, v) -> c.fix263StepInterpolationStutter = v));
        list.add(new BoolOption("fix263TickStepInterpolation", Category.VANILLA_FIXES, MC_26_3_PLUS, true,
                c -> c.fix263TickStepInterpolation, (c, v) -> c.fix263TickStepInterpolation = v));
        list.add(new BoolOption("smoothInventoryEntityPreview", Category.VANILLA_FIXES, ALL_VERSIONS, true,
                c -> c.smoothInventoryEntityPreview, (c, v) -> c.smoothInventoryEntityPreview = v));
        list.add(new BoolOption("fixPausePartialTickJump", Category.VANILLA_FIXES, MC_1_12_2_TO_1_20_1, true,
                c -> c.fixPausePartialTickJump, (c, v) -> c.fixPausePartialTickJump = v));
        list.add(new BoolOption("fixRotationPacketBreaksLerp", Category.VANILLA_FIXES, MC_1_16_5_AND_1_20_1, true,
                c -> c.fixRotationPacketBreaksLerp, (c, v) -> c.fixRotationPacketBreaksLerp = v));
        list.add(new BoolOption("fixTrigOverflowAnimationFreeze", Category.VANILLA_FIXES, MC_1_12_2_TO_1_21_1, true,
                c -> c.fixTrigOverflowAnimationFreeze, (c, v) -> c.fixTrigOverflowAnimationFreeze = v));
        list.add(new BoolOption("fixStaticEntityTeleportSync", Category.VANILLA_FIXES, MC_1_12_2_TO_26_1_2, true,
                c -> c.fixStaticEntityTeleportSync, (c, v) -> c.fixStaticEntityTeleportSync = v));
        list.add(new BoolOption("fixRapidInputPoseDoubleBounce", Category.VANILLA_FIXES, ALL_VERSIONS, true,
                c -> c.fixRapidInputPoseDoubleBounce, (c, v) -> c.fixRapidInputPoseDoubleBounce = v));
        list.add(new LongOption("localInputGuardWindowMs", Category.VANILLA_FIXES, ALL_VERSIONS,
                SoloSyncConstants.DEFAULT_LOCAL_INPUT_GUARD_WINDOW_MS,
                SoloSyncConstants.MIN_LOCAL_INPUT_GUARD_WINDOW_MS,
                SoloSyncConstants.MAX_LOCAL_INPUT_GUARD_WINDOW_MS, 10L,
                Arrays.asList(50L, 100L, 150L, 200L, 250L, 350L, 450L, 600L), DisplayFormat.MILLIS,
                c -> c.localInputGuardWindowMs, (c, v) -> c.localInputGuardWindowMs = v));
        list.add(new BoolOption("fixMovingProjectileClientDeflection", Category.VANILLA_FIXES, MC_1_12_2_TO_26_1_2, true,
                c -> c.fixMovingProjectileClientDeflection, (c, v) -> c.fixMovingProjectileClientDeflection = v));
        list.add(new BoolOption("fixScreenRenderPartialTick", Category.VANILLA_FIXES, MC_1_21_1, true,
                c -> c.fixScreenRenderPartialTick, (c, v) -> c.fixScreenRenderPartialTick = v));
        list.add(new BoolOption("smoothHoglinAndShulkerAnimations", Category.VANILLA_FIXES, ALL_VERSIONS, true,
                c -> c.smoothHoglinAndShulkerAnimations, (c, v) -> c.smoothHoglinAndShulkerAnimations = v));
        list.add(new BoolOption("fixExperienceOrbJitter", Category.VANILLA_FIXES, MC_1_21_1, true,
                c -> c.fixExperienceOrbJitter, (c, v) -> c.fixExperienceOrbJitter = v));
        list.add(new BoolOption("smoothSquidMovement", Category.VANILLA_FIXES, MC_1_12_2_TO_1_21_1, true,
                c -> c.smoothSquidMovement, (c, v) -> c.smoothSquidMovement = v));
        list.add(new BoolOption("smoothSpawnerMobSpin", Category.VANILLA_FIXES, ALL_VERSIONS, true,
                c -> c.smoothSpawnerMobSpin, (c, v) -> c.smoothSpawnerMobSpin = v));
        list.add(new BoolOption("fixCapeSpawnAndElytraJitter", Category.VANILLA_FIXES, ALL_VERSIONS, true,
                c -> c.fixCapeSpawnAndElytraJitter, (c, v) -> c.fixCapeSpawnAndElytraJitter = v));
        list.add(new BoolOption("smoothSwimPitchTransition", Category.VANILLA_FIXES, MC_1_16_5_AND_1_20_1, true,
                c -> c.smoothSwimPitchTransition, (c, v) -> c.smoothSwimPitchTransition = v));
        list.add(new BoolOption("fix112GuiEnchantmentAndHeadLerp", Category.VANILLA_FIXES, MC_1_12_2, true,
                c -> c.fix112GuiEnchantmentAndHeadLerp, (c, v) -> c.fix112GuiEnchantmentAndHeadLerp = v));
        list.add(new BoolOption("fixSkeletonStrafingLookJitter", Category.VANILLA_FIXES, ALL_VERSIONS, true,
                c -> c.fixSkeletonStrafingLookJitter, (c, v) -> c.fixSkeletonStrafingLookJitter = v));
        list.add(new BoolOption("fixDisplayEntityInterpolationSync", Category.VANILLA_FIXES, MC_26_X, true,
                c -> c.fixDisplayEntityInterpolationSync, (c, v) -> c.fixDisplayEntityInterpolationSync = v));
        list.add(new BoolOption("fixExperienceOrbLavaDesync", Category.VANILLA_FIXES, MC_1_12_2_TO_26_3, true,
                c -> c.fixExperienceOrbLavaDesync, (c, v) -> c.fixExperienceOrbLavaDesync = v));
        list.add(new BoolOption("fixArmorStandSpawnRotation", Category.VANILLA_FIXES, MC_1_12_2_TO_26_3, true,
                c -> c.fixArmorStandSpawnRotation, (c, v) -> c.fixArmorStandSpawnRotation = v));
        list.add(new BoolOption("fix263DelayedBlockBreakSync", Category.VANILLA_FIXES, MC_26_3, true,
                c -> c.fix263DelayedBlockBreakSync, (c, v) -> c.fix263DelayedBlockBreakSync = v));
        list.add(new BoolOption("fixCreativeAttackBreakDelay", Category.VANILLA_FIXES, MC_26_3_PLUS, true,
                c -> c.fixCreativeAttackBreakDelay, (c, v) -> c.fixCreativeAttackBreakDelay = v));
        list.add(new BoolOption("fixCrowdPathStuckJitter", Category.VANILLA_FIXES, MC_26_3, true,
                c -> c.fixCrowdPathStuckJitter, (c, v) -> c.fixCrowdPathStuckJitter = v));
        list.add(new BoolOption("fixGhostBlockAndItemFrameSync", Category.VANILLA_FIXES, MC_26_1_2_AND_26_3, true,
                c -> c.fixGhostBlockAndItemFrameSync, (c, v) -> c.fixGhostBlockAndItemFrameSync = v));

        // === debug 分组 ===
        list.add(new BoolOption("renderServerHitboxes", Category.DEBUG, ALL_VERSIONS, false,
                c -> c.renderServerHitboxes, (c, v) -> c.renderServerHitboxes = v));
        list.add(new BoolOption("showDebugSyncHud", Category.DEBUG, ALL_VERSIONS, false,
                c -> c.showDebugSyncHud, (c, v) -> c.showDebugSyncHud = v));

        ALL_OPTIONS = Collections.unmodifiableList(list);
    }

    private SoloSyncConfigSchema() {
    }

    /** 返回全量声明式配置项列表 */
    public static List<OptionSpec<?>> allOptions() {
        return ALL_OPTIONS;
    }

    /** 返回适用于指定 Minecraft 版本位掩码的全部配置项（按分组与声明顺序） */
    public static List<OptionSpec<?>> optionsForVersion(int versionFlag) {
        List<OptionSpec<?>> result = new ArrayList<>();
        for (OptionSpec<?> opt : ALL_OPTIONS) {
            if (opt.appliesTo(versionFlag)) {
                result.add(opt);
            }
        }
        return result;
    }

    /** 返回适用于指定版本与指定分组的配置项 */
    public static List<OptionSpec<?>> optionsFor(int versionFlag, Category category) {
        List<OptionSpec<?>> result = new ArrayList<>();
        for (OptionSpec<?> opt : ALL_OPTIONS) {
            if (opt.category == category && opt.appliesTo(versionFlag)) {
                result.add(opt);
            }
        }
        return result;
    }

    /** 按 Schema 复制配置对象全部字段 */
    public static void copyValues(SoloSyncConfig src, SoloSyncConfig dst) {
        for (OptionSpec<?> opt : ALL_OPTIONS) {
            opt.copy(src, dst);
        }
    }

    /** 按 Schema 统一校验与钳制全部配置字段 */
    public static void sanitizeValues(SoloSyncConfig cfg) {
        for (OptionSpec<?> opt : ALL_OPTIONS) {
            opt.sanitize(cfg);
        }
    }

    /** 在预设列表中寻找最接近当前双精度值的候选预设 */
    public static double nearestDouble(List<Double> presets, double value) {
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

    /** 在预设列表中寻找最接近当前单精度值的候选预设 */
    public static float nearestFloat(List<Float> presets, float value) {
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

    /** 在预设列表中寻找最接近当前长整型值的候选预设 */
    public static long nearestLong(List<Long> presets, long value) {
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

    /**
     * 将单精度浮点按十进制字面量无损转为双精度浮点，避免 Forge 与 NeoForge 配置区间因二进制尾数扩张拒绝合法最小值（如 0.05）。
     */
    public static double floatToExactDecimalDouble(float value) {
        if (!Float.isFinite(value)) {
            return 0.0;
        }
        return Double.parseDouble(Float.toString(value));
    }
}
