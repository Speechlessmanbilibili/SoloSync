/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.ChunkOriginHolder;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.16.5 Forge 区块渲染段编译任务原点与两阶段编译起始栅栏绑定 Mixin。
 */
@Mixin(ChunkRenderDispatcher.ChunkRender.class)
public abstract class RenderChunkMixin {

    @Shadow
    public abstract BlockPos getOrigin();

    @Inject(method = "createCompileTask", at = @At("RETURN"))
    private void solosync$attachChunkOrigin(CallbackInfoReturnable<?> cir) {
        Object task = cir.getReturnValue();
        if (task instanceof ChunkOriginHolder) {
            BlockPos origin = this.getOrigin();
            if (origin != null) {
                ChunkOriginHolder holder = (ChunkOriginHolder) task;
                holder.solosync$setChunkOrigin(origin.getX(), origin.getY(), origin.getZ());
                holder.solosync$setCompileStartSeq(SoloSyncClientRuntime.captureSectionCompileStartSeq());
            }
        }
    }
}
