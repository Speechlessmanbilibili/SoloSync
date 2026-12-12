/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.entity.Entity;
import net.minecraftforge.client.MinecraftForgeClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 世界渲染器下落方块无缝补绘 Mixin。
 * 在光照贴图关闭前、且仅于主渲染阶段（pass 0）补绘暂留着陆方块，避免暗处缺光与双阶段重复绘制。
 */
@Mixin(RenderGlobal.class)
public abstract class RenderGlobalMixin {

    @Shadow
    private WorldClient world;

    @Inject(
            method = "renderEntities",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/EntityRenderer;disableLightmap()V",
                    shift = At.Shift.BEFORE
            )
    )
    private void solosync$renderHeldFallingBlocks(Entity renderViewEntity, ICamera camera,
                                                  float partialTicks, CallbackInfo ci) {
        if (this.world == null || MinecraftForgeClient.getRenderPass() != 0) {
            return;
        }
        SoloSyncClientRuntime.renderHeldFallingBlocks(this.world, renderViewEntity, partialTicks);
    }
}
