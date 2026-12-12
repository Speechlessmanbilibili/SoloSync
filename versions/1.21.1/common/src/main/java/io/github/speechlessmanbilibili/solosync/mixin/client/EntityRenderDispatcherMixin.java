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
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.21.1 实体渲染调度器 Mixin。
 * <ul>
 *   <li>在物品栏 3D 实体预览期间将硬编码的 1.0F 局部刻替换为当前帧真实局部刻（MC-265935）。</li>
 *   <li>当单人模式下开启原版碰撞箱显示（F3 + B）且配置启用 renderServerHitboxes 时，同屏绘制内置服务端实体真实碰撞箱。</li>
 * </ul>
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {

    @Shadow
    private static void renderServerSideHitbox(PoseStack poseStack, Entity entity, MultiBufferSource bufferSource) {
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private <E extends Entity> float solosync$useFramePartialTickInInventory(float partialTicks, E entity) {
        if (SoloSyncClientRuntime.isRenderingInventoryEntity()
                && SoloSyncConfig.get().smoothInventoryEntityPreview) {
            boolean ignoreFreeze = entity.level() == null || !entity.level().tickRateManager().isEntityFrozen(entity);
            return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(ignoreFreeze);
        }
        return partialTicks;
    }

    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderHitbox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/entity/Entity;FFFF)V",
                    shift = At.Shift.AFTER
            )
    )
    private <E extends Entity> void solosync$renderDebugServerHitbox(E entity, double x, double y, double z,
                                                                     float rotationYaw, float partialTicks,
                                                                     PoseStack poseStack, MultiBufferSource buffer,
                                                                     int packedLight, CallbackInfo ci) {
        if (SoloSyncConfig.get().renderServerHitboxes && SoloSyncClientRuntime.isLocalSingleplayer()) {
            try {
                renderServerSideHitbox(poseStack, entity, buffer);
            } catch (Throwable ignored) {
                // 仅用于单人调试可视化，跨线程读取内置服务端实体集合异常时静默跳过，避免中断主渲染
            }
        }
    }
}
