/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 1.21.1 区块段编译任务与已编译区块快照共享的两阶段起始栅栏序号访问器。
 * 将编译起始序号直接绑定到每次编译产生的独立对象实例，避免并发重载覆盖单字段引发竞态误释。
 */
public interface CompileStartSeqAccessor {

    long solosync$getCompileStartSeq();

    void solosync$setCompileStartSeq(long seq);
}
