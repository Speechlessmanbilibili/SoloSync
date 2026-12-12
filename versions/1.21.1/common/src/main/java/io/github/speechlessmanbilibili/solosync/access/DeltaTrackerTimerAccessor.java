/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 1.21.1 DeltaTracker.Timer 纳秒级锁相与刻后局部刻重算扩展接口。
 */
public interface DeltaTrackerTimerAccessor {

    /** 在客户端逻辑刻结束后按纳秒或毫秒时间守恒重算当帧局部刻 */
    void solosync$recomputeAfterClientTicks(long nowNanos, long nowMillis);

    /** 锁步消费服务端新刻时将局部刻对齐至连续锁相目标值并同步基准 */
    void solosync$alignPhase(float targetPartialTick, long nowNanos, long nowMillis);

    /** 锁步跳过早到的冗余客户端刻时将局部刻保持在目标刻尾并同步基准 */
    void solosync$holdPhaseAtEnd(float targetPartialTick, long nowNanos, long nowMillis);
}
