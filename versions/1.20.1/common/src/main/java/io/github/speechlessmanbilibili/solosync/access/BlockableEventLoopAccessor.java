/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * BlockableEventLoop 任务队列排空访问器，用于在单人客户端刻前直接消费入站网络包回调，避免重复调用 Connection.tick()。
 */
public interface BlockableEventLoopAccessor {

    /** 立即排空事件循环中已投递的待执行任务 */
    void solosync$runAllTasks();
}
