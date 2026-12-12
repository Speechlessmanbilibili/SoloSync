/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.WorldServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 实体渲染调度器 Mixin。
 * 负责物品栏 3D 实体预览真实 partialTick 注入与调试用服务端真实碰撞箱绿色线框绘制。
 */
@Mixin(RenderManager.class)
public abstract class RenderManagerMixin {

    @ModifyVariable(method = "renderEntity", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private float solosync$useFramePartialTickInInventory(float partialTicks) {
        if (SoloSyncClientRuntime.isRenderingInventoryEntity()
                && SoloSyncConfig.get().smoothInventoryEntityPreview) {
            return Minecraft.getMinecraft().getRenderPartialTicks();
        }
        return partialTicks;
    }

    @Inject(
            method = "renderEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/RenderManager;renderDebugBoundingBox(Lnet/minecraft/entity/Entity;DDDFF)V",
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$renderDebugServerHitbox(Entity entityIn, double x, double y, double z,
                                                  float yaw, float partialTicks, boolean skipDebugBox,
                                                  CallbackInfo ci) {
        if (!SoloSyncConfig.get().renderServerHitboxes || !SoloSyncClientRuntime.isLocalSingleplayer()) {
            return;
        }
        IntegratedServer server = Minecraft.getMinecraft().getIntegratedServer();
        if (server == null || entityIn.world == null) {
            return;
        }
        Entity serverEntity;
        try {
            WorldServer serverWorld = server.getWorld(entityIn.world.provider.getDimension());
            if (serverWorld == null) {
                return;
            }
            serverEntity = serverWorld.getEntityByID(entityIn.getEntityId());
        } catch (Throwable ignored) {
            return;
        }
        if (serverEntity == null) {
            return;
        }
        double renderX = entityIn.lastTickPosX + (entityIn.posX - entityIn.lastTickPosX) * (double) partialTicks;
        double renderY = entityIn.lastTickPosY + (entityIn.posY - entityIn.lastTickPosY) * (double) partialTicks;
        double renderZ = entityIn.lastTickPosZ + (entityIn.posZ - entityIn.lastTickPosZ) * (double) partialTicks;

        AxisAlignedBB box = serverEntity.getEntityBoundingBox()
                .offset(-serverEntity.posX, -serverEntity.posY, -serverEntity.posZ)
                .offset(x + (serverEntity.posX - renderX), y + (serverEntity.posY - renderY), z + (serverEntity.posZ - renderZ));

        GlStateManager.depthMask(false);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.disableBlend();
        try {
            RenderGlobal.drawBoundingBox(
                    box.minX, box.minY, box.minZ,
                    box.maxX, box.maxY, box.maxZ,
                    0.0F, 1.0F, 0.0F, 1.0F
            );
        } finally {
            GlStateManager.enableTexture2D();
            GlStateManager.enableLighting();
            GlStateManager.enableCull();
            GlStateManager.disableBlend();
            GlStateManager.depthMask(true);
        }
    }
}
