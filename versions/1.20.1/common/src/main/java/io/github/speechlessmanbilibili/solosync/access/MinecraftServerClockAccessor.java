/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * MinecraftServer 调度时钟补偿接口，用于在锁步等待客户端后同步推迟 nextTickTime，防止服务端误追刻。
 */
public interface MinecraftServerClockAccessor {

    /** 按等待客户端消耗的纳秒数补偿服务端下一刻截止时间戳（毫秒精度下内部保留亚毫秒余数） */
    void solosync$compensateTickDeadlineNanos(long waitedNanos);
}
