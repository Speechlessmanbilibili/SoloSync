/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 1.16.5 客户端 Timer 局部刻纳秒级锁相与重算扩展访问接口。
 */
public interface TimerAccessor {

    /** 依据当前最新纳秒与毫秒时间戳重算当帧局部刻并推进时间基准 */
    void solosync$recomputeAfterClientTicks(long nowNanos, long nowMillis);

    /** 锁步消费新服务端刻时，将局部刻对齐至连续锁相目标值并刷新计时基准 */
    void solosync$alignPhase(float targetPartialTick, long nowNanos, long nowMillis);

    /** 锁步跳过早到的冗余客户端刻时，将局部刻钳制在目标刻尾并刷新计时基准 */
    void solosync$holdPhaseAtEnd(float targetPartialTick, long nowNanos, long nowMillis);
}
