/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 注入至 1.20.1 Timer 的内部扩展接口，用于在客户端逻辑刻结束后重算局部刻与锁步纳秒锁相。
 */
public interface TimerAccessor {

    /**
     * 依据当前最新纳秒与毫秒时间戳重算当帧局部刻并推进时间基准，确保长期时钟不漂移。
     *
     * @param nowNanos  当前单调纳秒时间戳（Util.getNanos()）
     * @param nowMillis 当前毫秒时间戳（Util.getMillis()）
     */
    void solosync$recomputeAfterClientTicks(long nowNanos, long nowMillis);

    /**
     * 锁步消费新服务端刻时，将局部刻对齐至连续锁相目标值并刷新计时基准。
     */
    void solosync$alignPhase(float targetPartialTick, long nowNanos, long nowMillis);

    /**
     * 锁步跳过早到的冗余客户端刻时，将局部刻钳制在目标刻尾并刷新计时基准，防止画面倒退跳变。
     */
    void solosync$holdPhaseAtEnd(float targetPartialTick, long nowNanos, long nowMillis);
}
