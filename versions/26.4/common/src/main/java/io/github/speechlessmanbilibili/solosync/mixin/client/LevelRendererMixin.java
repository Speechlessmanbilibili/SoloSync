/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.4 世界渲染器下落方块无缝补绘 Mixin。
 * 自 26.3 起 LevelRenderer 已移除实例字段 level，故通过 Minecraft.getInstance().level 获取当前客户端世界。
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {

    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void solosync$submitHeldFallingBlocks(PoseStack poseStack, LevelRenderState levelRenderState,
                                                  SubmitNodeCollector output, CallbackInfo ci) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Vec3 camPos = levelRenderState.cameraRenderState.pos;
        SoloSyncClientRuntime.submitHeldFallingBlocks(
                level, camPos.x(), camPos.y(), camPos.z(), poseStack, output
        );
    }
}
