/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.SpawnerRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.16.5 Fabric 刷怪笼展示生物局部刻防抽搐 Mixin（MC-111339）。
 */
@Mixin(SpawnerRenderer.class)
public abstract class SpawnerRendererMixin {

    @Redirect(
            method = "render(Lnet/minecraft/world/level/block/entity/SpawnerBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
            )
    )
    private void solosync$renderUntickedSpawnerMobAtZeroPartialTick(
            EntityRenderDispatcher dispatcher, Entity entity, double x, double y, double z,
            float rotY, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        float effectivePartialTick = SoloSyncConfig.get().smoothSpawnerMobSpin ? 0.0F : partialTick;
        dispatcher.render(entity, x, y, z, rotY, effectivePartialTick, poseStack, buffer, packedLight);
    }
}
