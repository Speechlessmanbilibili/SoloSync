/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 服务端区块缓存实体追踪延后调度接口，用于将纯单人模式的 ChunkMap.tick() 移至实体刻之后执行。
 */
public interface DeferredEntitySyncAccessor {

    /** 控制本次区块缓存刻期间是否将实体追踪广播延后至实体刻之后 */
    void solosync$setDeferEntityTrackerTick(boolean defer);

    /** 在实体刻完成后立即冲刷被延后的实体位置广播 */
    void solosync$flushDeferredEntityTrackerTick();
}
