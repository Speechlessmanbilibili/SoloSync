/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.CompileStartSeqAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.4 区块段两阶段编译起始与网格上传完成监听 Mixin。
 * 编译起始序号通过任务对象透传到每个独立的 CompiledSectionMesh 实例，上传提交时直接读取该网格对象自带序号，
 * 根除旧网格在 UberGpuBuffer 异步回调中误读新任务序号导致提前释放下落方块的竞态。
 */
@Mixin(SectionRenderDispatcher.RenderSection.class)
public abstract class RenderSectionMixin {

    @Shadow
    public abstract long getSectionNode();

    /** 仅在主线程 createCompileTask HEAD 到 RETURN 间暂存本次任务起始序号 */
    @Unique
    private long solosync$creatingCompileStartSeq = 0L;

    @Inject(method = "createCompileTask", at = @At("HEAD"))
    private void solosync$captureCompileStart(RenderSectionRegion region, CallbackInfoReturnable<?> cir) {
        this.solosync$creatingCompileStartSeq = SoloSyncClientRuntime.captureSectionCompileStartSeq();
    }

    @Inject(method = "createCompileTask", at = @At("RETURN"))
    private void solosync$bindCompileStartToTask(RenderSectionRegion region, CallbackInfoReturnable<?> cir) {
        Object task = cir.getReturnValue();
        if (task instanceof CompileStartSeqAccessor accessor) {
            accessor.solosync$setCompileStartSeq(this.solosync$creatingCompileStartSeq);
        }
    }

    @Inject(method = "setSectionMesh", at = @At("TAIL"))
    private void solosync$onSectionMeshUploaded(SectionMesh sectionMesh, CallbackInfoReturnable<SectionMesh> cir) {
        if (sectionMesh instanceof CompiledSectionMesh && sectionMesh instanceof CompileStartSeqAccessor accessor) {
            long compileStartSeq = accessor.solosync$getCompileStartSeq();
            if (compileStartSeq > 0L) {
                long node = this.getSectionNode();
                BlockPos origin = new BlockPos(
                        SectionPos.sectionToBlockCoord(SectionPos.x(node)),
                        SectionPos.sectionToBlockCoord(SectionPos.y(node)),
                        SectionPos.sectionToBlockCoord(SectionPos.z(node))
                );
                SoloSyncClientRuntime.notifySectionUploaded(origin, compileStartSeq);
            }
        }
    }
}
