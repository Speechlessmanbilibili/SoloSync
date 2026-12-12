/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.CompileStartSeqAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.21.1 区块段两阶段编译起点捕获与网格上传完成监听 Mixin。
 * 编译起始序号通过任务对象透传到每个独立的 CompiledSection 实例，上传时读取该实例自带序号，避免单字段覆盖竞态。
 */
@Mixin(SectionRenderDispatcher.RenderSection.class)
public abstract class RenderSectionMixin {

    @Shadow
    @Final
    BlockPos.MutableBlockPos origin;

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

    @Inject(method = "setCompiled", at = @At("TAIL"))
    private void solosync$onSectionCompiled(SectionRenderDispatcher.CompiledSection compiled, CallbackInfo ci) {
        if (compiled != SectionRenderDispatcher.CompiledSection.UNCOMPILED
                && compiled instanceof CompileStartSeqAccessor accessor) {
            long compileStartSeq = accessor.solosync$getCompileStartSeq();
            if (compileStartSeq > 0L) {
                SoloSyncClientRuntime.notifySectionUploaded(this.origin, compileStartSeq);
            }
        }
    }
}
