/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.CompileStartSeqAccessor;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 1.20.1 区块重建任务两阶段栅栏序号透传 Mixin。
 * 将主线程创建任务时捕获的栅栏序号透传至本次编译新创建的 CompiledChunk 实例。
 */
@Mixin(targets = "net.minecraft.client.renderer.chunk.ChunkRenderDispatcher$RenderChunk$RebuildTask")
public abstract class RebuildTaskMixin implements CompileStartSeqAccessor {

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

    @ModifyVariable(method = "doTask", at = @At("STORE"), ordinal = 0)
    private ChunkRenderDispatcher.CompiledChunk solosync$attachSeqToCompiledChunk(
            ChunkRenderDispatcher.CompiledChunk compiled) {
        if (compiled instanceof CompileStartSeqAccessor accessor && this.solosync$compileStartSeq > 0L) {
            accessor.solosync$setCompileStartSeq(this.solosync$compileStartSeq);
        }
        return compiled;
    }
}
