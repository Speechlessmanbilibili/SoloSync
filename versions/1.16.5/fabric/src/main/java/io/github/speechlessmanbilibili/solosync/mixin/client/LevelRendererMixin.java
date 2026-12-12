/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Matrix4f;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 世界渲染器下落方块无缝补绘 Mixin。
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {

    @Shadow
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
    private void solosync$renderHeldFallingBlocks(PoseStack originalPoseStack, float partialTick, long finishNanoTime,
                                                  boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
                                                  LightTexture lightTexture, Matrix4f projectionMatrix, CallbackInfo ci) {
        if (this.level == null) {
            return;
        }
        Vec3 camPos = camera.getPosition();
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
