/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.ChunkOriginHolder;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.renderer.RegionRenderCacheBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/**
 * 1.16.5 Forge 区块重建任务上传完成监听 Mixin，避免绑定编译器生成的 lambda 名称。
 */
@Mixin(targets = "net.minecraft.client.renderer.chunk.ChunkRenderDispatcher$ChunkRender$RebuildTask")
public abstract class RebuildTaskMixin implements ChunkOriginHolder {

    @Unique
    private boolean solosync$hasOrigin;

    @Unique
    private int solosync$originX;

    @Unique
    private int solosync$originY;

    @Unique
    private int solosync$originZ;

    @Unique
    private long solosync$compileStartSeq;

    @Override
    public void solosync$setChunkOrigin(int x, int y, int z) {
        this.solosync$hasOrigin = true;
        this.solosync$originX = x;
        this.solosync$originY = y;
        this.solosync$originZ = z;
    }

    @Override
    public boolean solosync$hasChunkOrigin() {
        return this.solosync$hasOrigin;
    }

    @Override
    public int solosync$getChunkOriginX() {
        return this.solosync$originX;
    }

    @Override
    public int solosync$getChunkOriginY() {
        return this.solosync$originY;
    }

    @Override
    public int solosync$getChunkOriginZ() {
        return this.solosync$originZ;
    }

    @Override
    public void solosync$setCompileStartSeq(long seq) {
        this.solosync$compileStartSeq = seq;
    }

    @Override
    public long solosync$getCompileStartSeq() {
        return this.solosync$compileStartSeq;
    }

    @Inject(method = "doTask", at = @At("RETURN"))
    private void solosync$onRebuildTaskScheduled(RegionRenderCacheBuilder buffers,
                                                 CallbackInfoReturnable<CompletableFuture<?>> cir) {
        if (!this.solosync$hasOrigin) {
            return;
        }
        CompletableFuture<?> future = cir.getReturnValue();
        if (future == null) {
            return;
        }
        final int ox = this.solosync$originX;
        final int oy = this.solosync$originY;
        final int oz = this.solosync$originZ;
        final long compileStartSeq = this.solosync$compileStartSeq;
        future.thenAccept(result -> {
            // ChunkTaskResult 在 1.16.5 中为包级私有枚举，以枚举名判断避免跨包访问受限
            if (result instanceof Enum && "SUCCESSFUL".equals(((Enum<?>) result).name())) {
                SoloSyncClientRuntime.notifySectionUploaded(ox, oy, oz, compileStartSeq);
            }
        });
    }
}
