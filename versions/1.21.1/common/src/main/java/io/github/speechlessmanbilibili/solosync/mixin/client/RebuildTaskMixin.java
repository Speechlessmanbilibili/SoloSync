/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.CompileStartSeqAccessor;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 1.21.1 区块段重建任务两阶段栅栏序号透传 Mixin。
 * 将主线程创建任务时捕获的栅栏序号透传至本次编译新创建的 CompiledSection 实例。
 */
@Mixin(targets = "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection$RebuildTask")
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
    private SectionRenderDispatcher.CompiledSection solosync$attachSeqToCompiledSection(
            SectionRenderDispatcher.CompiledSection compiled) {
        if (compiled instanceof CompileStartSeqAccessor accessor && this.solosync$compileStartSeq > 0L) {
            accessor.solosync$setCompileStartSeq(this.solosync$compileStartSeq);
        }
        return compiled;
    }
}
