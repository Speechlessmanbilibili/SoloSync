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
 * 1.20.1 实体渲染调度器 Mixin。
 * <ul>
 *   <li>在物品栏 3D 实体预览期间将硬编码的 1.0F 局部刻替换为当前帧真实局部刻（MC-265935）。</li>
 *   <li>在单人模式开启 F3 + B 碰撞箱且配置启用 renderServerHitboxes 时，以绿色线框绘制服务端真实实体碰撞箱。</li>
 * </ul>
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 1)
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
        // 仅用于单人调试可视化，对跨线程查询服务端实体集合做好异常兜底，防止并发增删实体时偶发中断渲染
        Entity serverEntity;
        try {
            ServerLevel serverLevel = server.getLevel(entity.level().dimension());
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
        // 以插值后的客户端渲染坐标为基准求偏移，确保与 renderHitbox 的局部坐标系严格对齐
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
