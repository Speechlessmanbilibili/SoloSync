/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.core;

/**
 * 客户端逻辑刻执行完毕后的局部刻重算工具。
 *
 * <p>原版渲染帧先根据刻前时间戳计算局部刻，随后才运行客户端逻辑刻。若本次逻辑刻耗时较长，
 * 随后绘制画面时就会沿用“过去时间点”的局部刻，导致周期性微抖动。
 * 本工具在逻辑刻结束后依据最新时间戳重算当帧局部刻，并按整数毫秒严格守恒同步推进时间基准。
 */
public final class PartialTickCalculator {

    /** 局部刻允许的最大上限，严格小于 1.0 以避免跨刻外推造成实体穿模 */
    public static final float MAX_PARTIAL_TICK = 0.9999f;

    /**
     * 局部刻时间守恒重算结果：consumedMs 为应加到 lastMs 的精确整数毫秒，updatedPartial 为同步后的最新局部刻。
     */
    public static final class TimeConservingUpdate {
        public final long consumedMs;
        public final float updatedPartial;

        public TimeConservingUpdate(long consumedMs, float updatedPartial) {
            this.consumedMs = consumedMs;
            this.updatedPartial = updatedPartial;
        }
    }

    /**
     * 局部刻纳秒级时间守恒重算结果：consumedNanos 为应加到 lastNanos 的精确纳秒数，updatedPartial 为同步后的最新局部刻。
     */
    public static final class NanoTimeConservingUpdate {
        public final long consumedNanos;
        public final float updatedPartial;

        public NanoTimeConservingUpdate(long consumedNanos, float updatedPartial) {
            this.consumedNanos = consumedNanos;
            this.updatedPartial = updatedPartial;
        }
    }

    private PartialTickCalculator() {
    }

    /**
     * 基于刻前局部刻与刻执行耗时重新计算当前帧局部刻。
     *
     * @param basePartialTick  刻前计算得到的原始局部刻，通常在 [0, 1) 内
     * @param elapsedMsInTicks 本帧执行客户端逻辑刻所额外消耗的毫秒数
     * @param msPerTick        当前生效的单刻毫秒数（支持 /tick rate 动态刻速）
     * @return 更新并钳制在 [0.0f, 0.9999f] 内的最新局部刻
     */
    public static float recomputeAfterClientTicks(float basePartialTick, float elapsedMsInTicks, float msPerTick) {
        if (!Float.isFinite(basePartialTick)) {
            return 0.0f;
        }
        if (msPerTick <= 0.0f || !Float.isFinite(msPerTick)) {
            return clamp(basePartialTick);
        }
        float safeElapsed = Math.max(0.0f, elapsedMsInTicks);
        float deltaPartial = safeElapsed / msPerTick;
        return clamp(basePartialTick + deltaPartial);
    }

    /**
     * 计算严格时间守恒的局部刻重算结果。
     * 通过先确定实际可安全消耗的整数毫秒 consumedMs，再用 consumedMs / msPerTick 更新局部刻，
     * 彻底消除浮点相减截断导致的 1 毫秒重复累加与长期时钟偏快。
     *
     * @param basePartialTick 刻前记录的局部刻
     * @param elapsedMs       从 lastMs 到当前时刻经过的整数毫秒
     * @param msPerTick       当前生效的单刻毫秒数
     * @return 包含同步推进毫秒数与新局部刻的结果对象
     */
    public static TimeConservingUpdate computeTimeConservingUpdate(float basePartialTick, long elapsedMs, float msPerTick) {
        float safeBase = Float.isFinite(basePartialTick) ? clamp(basePartialTick) : 0.0f;
        if (elapsedMs <= 0L || msPerTick <= 0.0f || !Float.isFinite(msPerTick)) {
            return new TimeConservingUpdate(0L, safeBase);
        }
        float maxAddablePartial = Math.max(0.0f, MAX_PARTIAL_TICK - safeBase);
        long maxConsumableMs = (long) Math.floor(maxAddablePartial * msPerTick);
        long consumedMs = Math.min(elapsedMs, Math.max(0L, maxConsumableMs));
        if (consumedMs <= 0L) {
            return new TimeConservingUpdate(0L, safeBase);
        }
        float updated = clamp(safeBase + ((float) consumedMs / msPerTick));
        return new TimeConservingUpdate(consumedMs, updated);
    }

    /**
     * 计算纳秒级严格时间守恒的局部刻重算结果，彻底消除 240Hz 及以上高刷屏上的整毫秒截断量化误差。
     *
     * @param basePartialTick 刻前或锁相后记录的局部刻
     * @param elapsedNanos    从上次纳秒基准到当前时刻经过的纳秒数
     * @param msPerTick       当前生效的单刻毫秒数（支持 /tick rate 动态刻速）
     * @return 包含同步推进纳秒数与新局部刻的结果对象
     */
    public static NanoTimeConservingUpdate computeTimeConservingUpdateNanos(float basePartialTick, long elapsedNanos, float msPerTick) {
        float safeBase = Float.isFinite(basePartialTick) ? clamp(basePartialTick) : 0.0f;
        if (elapsedNanos <= 0L || msPerTick <= 0.0f || !Float.isFinite(msPerTick)) {
            return new NanoTimeConservingUpdate(0L, safeBase);
        }
        double nanosPerTick = (double) msPerTick * 1_000_000.0;
        double maxAddablePartial = Math.max(0.0, (double) MAX_PARTIAL_TICK - (double) safeBase);
        long maxConsumableNanos = (long) Math.floor(maxAddablePartial * nanosPerTick);
        long consumedNanos = Math.min(elapsedNanos, Math.max(0L, maxConsumableNanos));
        if (consumedNanos <= 0L) {
            return new NanoTimeConservingUpdate(0L, safeBase);
        }
        float updated = clamp((float) ((double) safeBase + ((double) consumedNanos / nanosPerTick)));
        return new NanoTimeConservingUpdate(consumedNanos, updated);
    }

    /** 将局部刻安全钳制到 [0.0f, MAX_PARTIAL_TICK] */
    public static float clampPartialTick(float value) {
        if (!Float.isFinite(value)) {
            return 0.0f;
        }
        return clamp(value);
    }

    private static float clamp(float value) {
        if (value <= 0.0f) {
            return 0.0f;
        }
        return Math.min(value, MAX_PARTIAL_TICK);
    }
}
