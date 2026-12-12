/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.CompileSeqHolder;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 1.12.2 已编译区块快照两阶段栅栏序号持有 Mixin。
 */
@Mixin(CompiledChunk.class)
public abstract class CompiledChunkMixin implements CompileSeqHolder {

    @Unique
    private volatile long solosync$compileStartSeq = 0L;

    @Override
    public long solosync$getCompileStartSeq() {
        return this.solosync$compileStartSeq;
    }

    @Override
    public void solosync$setCompileStartSeq(long seq) {
        this.solosync$compileStartSeq = seq;
    }
}
