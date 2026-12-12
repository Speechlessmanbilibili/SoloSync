/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 1.16.5 区块编译任务原点坐标携带接口（不依赖具体映射包名，便于 Fabric 与 Forge 共享）。
 */
public interface ChunkOriginHolder {

    void solosync$setChunkOrigin(int x, int y, int z);

    boolean solosync$hasChunkOrigin();

    int solosync$getChunkOriginX();

    int solosync$getChunkOriginY();

    int solosync$getChunkOriginZ();

    void solosync$setCompileStartSeq(long seq);

    long solosync$getCompileStartSeq();
}
