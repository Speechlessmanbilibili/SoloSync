/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.CompileSeqHolder;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.renderer.chunk.ChunkCompileTaskGenerator;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.12.2 区块渲染段两阶段编译起点捕获与网格上传完成通知 Mixin。
 * 编译起始序号通过任务对象透传到每个独立的 CompiledChunk 实例，上传时直接读取该快照绑定序号，杜绝并发重载覆盖竞态。
 */
@Mixin(RenderChunk.class)
public abstract class RenderChunkMixin {

    @Shadow
    public abstract BlockPos getPosition();

    /** 仅在单线程 makeCompileTaskChunk HEAD 到 RETURN 间暂存本次任务起始序号 */
    @Unique
    private long solosync$creatingCompileStartSeq = 0L;

    @Inject(method = "makeCompileTaskChunk", at = @At("HEAD"))
    private void solosync$captureCompileStart(CallbackInfoReturnable<ChunkCompileTaskGenerator> cir) {
        this.solosync$creatingCompileStartSeq = SoloSyncClientRuntime.captureSectionCompileStartSeq();
    }

    @Inject(method = "makeCompileTaskChunk", at = @At("RETURN"))
    private void solosync$bindCompileStartToTask(CallbackInfoReturnable<ChunkCompileTaskGenerator> cir) {
        ChunkCompileTaskGenerator task = cir.getReturnValue();
        if (task instanceof CompileSeqHolder) {
            ((CompileSeqHolder) task).solosync$setCompileStartSeq(this.solosync$creatingCompileStartSeq);
        }
    }

    @Inject(method = "setCompiledChunk", at = @At("TAIL"))
    private void solosync$onChunkMeshUploaded(CompiledChunk compiledChunkIn, CallbackInfo ci) {
        if (compiledChunkIn != null && compiledChunkIn != CompiledChunk.DUMMY
                && compiledChunkIn instanceof CompileSeqHolder) {
            long compileStartSeq = ((CompileSeqHolder) compiledChunkIn).solosync$getCompileStartSeq();
            if (compileStartSeq > 0L) {
                SoloSyncClientRuntime.notifySectionUploaded(this.getPosition(), compileStartSeq);
            }
        }
    }
}
