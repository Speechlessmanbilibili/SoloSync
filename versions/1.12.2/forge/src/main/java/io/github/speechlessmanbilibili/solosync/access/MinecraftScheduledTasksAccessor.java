/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 1.12.2 客户端主线程 scheduledTasks 队列即时排空接口，避免重复调用 NetworkManager.processReceivedPackets() 造成双倍滴答。
 */
public interface MinecraftScheduledTasksAccessor {

    /** 立即排空 Minecraft.scheduledTasks 中由本地回环网络投递的入站数据包任务 */
    void solosync$drainScheduledTasks();
}
