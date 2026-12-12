/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.client.renderer.entity.EntityRendererManager;
import net.minecraft.client.renderer.tileentity.MobSpawnerTileEntityRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.16.5 Forge 刷怪笼展示生物局部刻防抽搐 Mixin（MC-111339）。
 */
@Mixin(MobSpawnerTileEntityRenderer.class)
public abstract class SpawnerRendererMixin {

    @Redirect(
            method = "render(Lnet/minecraft/tileentity/MobSpawnerTileEntity;FLcom/mojang/blaze3d/matrix/MatrixStack;Lnet/minecraft/client/renderer/IRenderTypeBuffer;II)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/EntityRendererManager;render(Lnet/minecraft/entity/Entity;DDDFFLcom/mojang/blaze3d/matrix/MatrixStack;Lnet/minecraft/client/renderer/IRenderTypeBuffer;I)V"
            )
    )
    private void solosync$renderUntickedSpawnerMobAtZeroPartialTick(
            EntityRendererManager dispatcher, Entity entity, double x, double y, double z,
            float rotY, float partialTick, MatrixStack poseStack, IRenderTypeBuffer buffer, int packedLight) {
        float effectivePartialTick = SoloSyncConfig.get().smoothSpawnerMobSpin ? 0.0F : partialTick;
        dispatcher.render(entity, x, y, z, rotY, effectivePartialTick, poseStack, buffer, packedLight);
    }
}
