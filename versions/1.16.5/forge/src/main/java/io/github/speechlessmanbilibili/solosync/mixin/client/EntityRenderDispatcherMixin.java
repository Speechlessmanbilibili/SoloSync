/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.EntityRendererManager;
import net.minecraft.entity.Entity;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.server.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Forge 实体渲染调度器 Mixin。
 */
@Mixin(EntityRendererManager.class)
public abstract class EntityRenderDispatcherMixin {

    @ModifyVariable(method = "render", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private float solosync$useFramePartialTickInInventory(float partialTicks) {
        if (SoloSyncClientRuntime.isRenderingInventoryEntity()
                && SoloSyncConfig.get().smoothInventoryEntityPreview) {
            return Minecraft.getInstance().getFrameTime();
        }
        return partialTicks;
    }

    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/EntityRendererManager;renderHitbox(Lcom/mojang/blaze3d/matrix/MatrixStack;Lcom/mojang/blaze3d/vertex/IVertexBuilder;Lnet/minecraft/entity/Entity;F)V",
                    shift = At.Shift.AFTER
            )
    )
    private <E extends Entity> void solosync$renderDebugServerHitbox(E entity, double x, double y, double z,
                                                                     float rotationYaw, float partialTicks,
                                                                     MatrixStack poseStack, IRenderTypeBuffer buffer,
                                                                     int packedLight, CallbackInfo ci) {
        if (!SoloSyncConfig.get().renderServerHitboxes || !SoloSyncClientRuntime.isLocalSingleplayer()) {
            return;
        }
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) {
            return;
        }
        Entity serverEntity;
        try {
            ServerWorld serverLevel = server.getLevel(entity.level.dimension());
            if (serverLevel == null) {
                return;
            }
            serverEntity = serverLevel.getEntity(entity.getId());
        } catch (Throwable ignored) {
            return;
        }
        if (serverEntity == null) {
            return;
        }
        double renderX = MathHelper.lerp(partialTicks, entity.xOld, entity.getX());
        double renderY = MathHelper.lerp(partialTicks, entity.yOld, entity.getY());
        double renderZ = MathHelper.lerp(partialTicks, entity.zOld, entity.getZ());
        poseStack.pushPose();
        try {
            poseStack.translate(
                    serverEntity.getX() - renderX,
                    serverEntity.getY() - renderY,
                    serverEntity.getZ() - renderZ
            );
            AxisAlignedBB box = serverEntity.getBoundingBox().move(-serverEntity.getX(), -serverEntity.getY(), -serverEntity.getZ());
            WorldRenderer.renderLineBox(poseStack, buffer.getBuffer(RenderType.lines()), box, 0.0F, 1.0F, 0.0F, 1.0F);
        } finally {
            poseStack.popPose();
        }
    }
}
