/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderBuffers;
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
 * 世界渲染器下落方块无缝补绘 Mixin。
 * 在实体渲染阶段结束前绘制仍等待区块网格上传的着陆下落方块，彻底消除落地瞬间闪空。
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {

    @Shadow
    @Nullable
    private ClientLevel level;

    @Shadow
    @Final
    private RenderBuffers renderBuffers;

    @Inject(
            method = "renderLevel",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;checkPoseStack(Lcom/mojang/blaze3d/vertex/PoseStack;)V",
                    ordinal = 0
            )
    )
    private void solosync$renderHeldFallingBlocks(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera,
                                                  GameRenderer gameRenderer, LightTexture lightTexture,
                                                  Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        if (this.level == null) {
            return;
        }
        Vec3 camPos = camera.getPosition();
        PoseStack poseStack = new PoseStack();
        SoloSyncClientRuntime.renderHeldFallingBlocks(
                this.level,
                camPos.x,
                camPos.y,
                camPos.z,
                poseStack,
                this.renderBuffers.bufferSource()
        );
    }
}
