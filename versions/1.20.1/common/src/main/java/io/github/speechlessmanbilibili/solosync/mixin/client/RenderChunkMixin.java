/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.CompileStartSeqAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.20.1 区块段编译起点两阶段栅栏捕获 Mixin。
 * 在主线程创建编译任务时捕获单调栅栏序号并绑定到返回的任务对象，避免并发重载覆盖单字段引发竞态误释。
 */
@Mixin(ChunkRenderDispatcher.RenderChunk.class)
public abstract class RenderChunkMixin {

    /** 仅在主线程 createCompileTask HEAD 到 RETURN 间暂存本次任务起始序号 */
    @Unique
    private long solosync$creatingCompileStartSeq = 0L;

    @Inject(method = "createCompileTask", at = @At("HEAD"))
    private void solosync$captureCompileStart(RenderRegionCache cache, CallbackInfoReturnable<?> cir) {
        this.solosync$creatingCompileStartSeq = SoloSyncClientRuntime.captureSectionCompileStartSeq();
    }

    @Inject(method = "createCompileTask", at = @At("RETURN"))
    private void solosync$bindCompileStartToTask(RenderRegionCache cache, CallbackInfoReturnable<?> cir) {
        Object task = cir.getReturnValue();
        if (task instanceof CompileStartSeqAccessor accessor) {
            accessor.solosync$setCompileStartSeq(this.solosync$creatingCompileStartSeq);
        }
    }
}
