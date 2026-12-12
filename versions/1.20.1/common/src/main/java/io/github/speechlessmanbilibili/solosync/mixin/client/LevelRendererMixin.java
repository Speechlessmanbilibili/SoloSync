/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.speechlessmanbilibili.solosync.access.CompileStartSeqAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.20.1 世界渲染器下落方块无缝补绘与区块网格上传通知 Mixin。
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {

    @Shadow
    @Nullable
    private ClientLevel level;

    @Shadow
    @Final
    private RenderBuffers renderBuffers;

    @Inject(method = "addRecentlyCompiledChunk", at = @At("TAIL"))
    private void solosync$onChunkMeshUploaded(ChunkRenderDispatcher.RenderChunk renderChunk, CallbackInfo ci) {
        if (renderChunk == null) {
            return;
        }
        ChunkRenderDispatcher.CompiledChunk compiled = renderChunk.getCompiledChunk();
        if (compiled instanceof CompileStartSeqAccessor accessor) {
            long compileStartSeq = accessor.solosync$getCompileStartSeq();
            if (compileStartSeq > 0L) {
                SoloSyncClientRuntime.notifySectionUploaded(renderChunk.getOrigin(), compileStartSeq);
            }
        }
    }

    @Inject(
            method = "renderLevel",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;checkPoseStack(Lcom/mojang/blaze3d/vertex/PoseStack;)V",
                    ordinal = 0
            )
    )
    private void solosync$renderHeldFallingBlocks(PoseStack originalPoseStack, float partialTick, long finishNanoTime,
                                                  boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
                                                  LightTexture lightTexture, Matrix4f projectionMatrix, CallbackInfo ci) {
        if (this.level == null) {
            return;
        }
        Vec3 camPos = camera.getPosition();
        // 1.20.1 的 originalPoseStack 已携带相机视角旋转矩阵，直接复用并由内部 pushPose 保护栈平衡
        SoloSyncClientRuntime.renderHeldFallingBlocks(
                this.level,
                camPos.x,
                camPos.y,
                camPos.z,
                originalPoseStack,
                this.renderBuffers.bufferSource()
        );
    }
}
