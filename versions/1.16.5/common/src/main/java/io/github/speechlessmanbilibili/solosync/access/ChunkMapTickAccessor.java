/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * ChunkMap / ChunkManager 受保护实体追踪广播方法 tick() 的跨包安全调用接口。
 */
public interface ChunkMapTickAccessor {

    /** 触发 ChunkMap / ChunkManager 的实体追踪位置广播（tick()） */
    void solosync$tickEntities();
}
