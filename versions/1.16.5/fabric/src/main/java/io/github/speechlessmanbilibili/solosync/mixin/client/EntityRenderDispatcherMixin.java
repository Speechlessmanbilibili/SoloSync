/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 实体渲染调度器 Mixin。
 * 负责物品栏 3D 实体预览真实 partialTick 注入与调试用服务端真实碰撞箱线框绘制。
 */
@Mixin(EntityRenderDispatcher.class)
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
                    target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderHitbox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/entity/Entity;F)V",
                    shift = At.Shift.AFTER
            )
    )
    private <E extends Entity> void solosync$renderDebugServerHitbox(E entity, double x, double y, double z,
                                                                     float rotationYaw, float partialTicks,
                                                                     PoseStack poseStack, MultiBufferSource buffer,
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
            ServerLevel serverLevel = server.getLevel(entity.level.dimension());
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
        double renderX = Mth.lerp(partialTicks, entity.xOld, entity.getX());
        double renderY = Mth.lerp(partialTicks, entity.yOld, entity.getY());
        double renderZ = Mth.lerp(partialTicks, entity.zOld, entity.getZ());
        poseStack.pushPose();
        try {
            poseStack.translate(
                    serverEntity.getX() - renderX,
                    serverEntity.getY() - renderY,
                    serverEntity.getZ() - renderZ
            );
            AABB box = serverEntity.getBoundingBox().move(-serverEntity.getX(), -serverEntity.getY(), -serverEntity.getZ());
            LevelRenderer.renderLineBox(poseStack, buffer.getBuffer(RenderType.lines()), box, 0.0F, 1.0F, 0.0F, 1.0F);
        } finally {
            poseStack.popPose();
        }
    }
}
