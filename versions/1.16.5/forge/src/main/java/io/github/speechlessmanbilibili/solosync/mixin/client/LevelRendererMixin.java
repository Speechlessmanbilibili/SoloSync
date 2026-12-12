/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderTypeBuffers;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.vector.Matrix4f;
import net.minecraft.util.math.vector.Vector3d;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Forge 世界渲染器下落方块无缝补绘 Mixin。
 */
@Mixin(WorldRenderer.class)
public abstract class LevelRendererMixin {

    @Shadow
    private ClientWorld level;

    @Shadow
    @Final
    private RenderTypeBuffers renderBuffers;

    @Inject(
            method = "renderLevel",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/WorldRenderer;checkPoseStack(Lcom/mojang/blaze3d/matrix/MatrixStack;)V",
                    ordinal = 0
            )
    )
    private void solosync$renderHeldFallingBlocks(MatrixStack originalPoseStack, float partialTick, long finishNanoTime,
                                                  boolean renderBlockOutline, ActiveRenderInfo camera, GameRenderer gameRenderer,
                                                  LightTexture lightTexture, Matrix4f projectionMatrix, CallbackInfo ci) {
        if (this.level == null) {
            return;
        }
        Vector3d camPos = camera.getPosition();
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
