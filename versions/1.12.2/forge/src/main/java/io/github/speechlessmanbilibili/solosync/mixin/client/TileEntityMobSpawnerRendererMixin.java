/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntityMobSpawnerRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.12.2 刷怪笼展示生物局部刻防抽搐 Mixin（MC-111339）。
 */
@Mixin(TileEntityMobSpawnerRenderer.class)
public abstract class TileEntityMobSpawnerRendererMixin {

    @Redirect(
            method = "renderMob",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/RenderManager;renderEntity(Lnet/minecraft/entity/Entity;DDDFFZ)V"
            )
    )
    private static void solosync$renderUntickedSpawnerMobAtZeroPartialTick(
            RenderManager renderManager, Entity entityIn, double x, double y, double z,
            float yaw, float partialTicks, boolean p_188391_10_) {
        float effectivePartialTicks = SoloSyncConfig.get().smoothSpawnerMobSpin ? 0.0F : partialTicks;
        renderManager.renderEntity(entityIn, x, y, z, yaw, effectivePartialTicks, p_188391_10_);
    }
}
