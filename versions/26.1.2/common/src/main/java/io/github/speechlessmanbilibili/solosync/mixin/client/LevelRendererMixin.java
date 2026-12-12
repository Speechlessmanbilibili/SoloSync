/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1.2 世界渲染器下落方块无缝补绘 Mixin。
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {

    @Shadow
    @Nullable
    private ClientLevel level;

    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void solosync$submitHeldFallingBlocks(PoseStack poseStack, LevelRenderState levelRenderState,
                                                  SubmitNodeCollector output, CallbackInfo ci) {
        if (this.level == null) {
            return;
        }
        Vec3 camPos = levelRenderState.cameraRenderState.pos;
        SoloSyncClientRuntime.submitHeldFallingBlocks(
                this.level, camPos.x(), camPos.y(), camPos.z(), poseStack, output
        );
    }
}
