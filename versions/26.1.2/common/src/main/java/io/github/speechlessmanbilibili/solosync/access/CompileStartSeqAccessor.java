/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 26.1.2 区块段编译任务与已编译网格共享的两阶段起始栅栏序号访问器。
 * 将编译起始序号直接绑定到每次编译产生的独立 CompiledSectionMesh 实例，避免 UberGpuBuffer 异步回调与新任务覆盖引发竞态误释。
 */
public interface CompileStartSeqAccessor {

    long solosync$getCompileStartSeq();

    void solosync$setCompileStartSeq(long seq);
}
