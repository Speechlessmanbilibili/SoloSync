/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.CompileSeqHolder;
import net.minecraft.client.renderer.chunk.ChunkCompileTaskGenerator;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 区块编译任务两阶段栅栏序号透传 Mixin。
 * 仅在 REBUILD_CHUNK 任务提交新 CompiledChunk 时将任务起始序号写入该快照，避免透明排序任务污染旧序号。
 */
@Mixin(ChunkCompileTaskGenerator.class)
public abstract class ChunkCompileTaskGeneratorMixin implements CompileSeqHolder {

    @Shadow
    @Final
    private ChunkCompileTaskGenerator.Type type;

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

    @Inject(method = "setCompiledChunk", at = @At("HEAD"))
    private void solosync$propagateCompileSeq(CompiledChunk compiledChunkIn, CallbackInfo ci) {
        if (this.type == ChunkCompileTaskGenerator.Type.REBUILD_CHUNK
                && this.solosync$compileStartSeq > 0L
                && compiledChunkIn != null
                && compiledChunkIn != CompiledChunk.DUMMY
                && compiledChunkIn instanceof CompileSeqHolder) {
            ((CompileSeqHolder) compiledChunkIn).solosync$setCompileStartSeq(this.solosync$compileStartSeq);
        }
    }
}
