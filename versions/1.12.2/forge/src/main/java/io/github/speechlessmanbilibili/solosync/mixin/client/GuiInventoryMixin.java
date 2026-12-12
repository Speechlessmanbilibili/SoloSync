/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.12.2 背包与坐骑物品栏 3D 实体预览丝滑插值修复 Mixin（MC-265935 与 MC-270630）。
 * 通过重定向 renderEntity 并结合局部保存与 try-finally，确保异常与嵌套调用下均不泄漏预览状态或污染历史朝向角。
 */
@Mixin(GuiInventory.class)
public abstract class GuiInventoryMixin {

    @Redirect(
            method = "drawEntityOnScreen",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/RenderManager;renderEntity(Lnet/minecraft/entity/Entity;DDDFFZ)V"
            )
    )
    private static void solosync$renderInventoryEntitySmoothly(RenderManager renderManager,
                                                             Entity entity,
                                                             double x, double y, double z,
                                                             float yaw, float partialTicks,
                                                             boolean skipDebugBox,
                                                             int posX, int posY, int scale,
                                                             float mouseX, float mouseY,
                                                             EntityLivingBase ent) {
        if (!SoloSyncConfig.get().smoothInventoryEntityPreview) {
            renderManager.renderEntity(entity, x, y, z, yaw, partialTicks, skipDebugBox);
            return;
        }
        float prevRenderYawOffset = ent.prevRenderYawOffset;
        float prevRotationYaw = ent.prevRotationYaw;
        float prevRotationPitch = ent.prevRotationPitch;
        ent.prevRenderYawOffset = ent.renderYawOffset;
        ent.prevRotationYaw = ent.rotationYaw;
        ent.prevRotationPitch = ent.rotationPitch;
        SoloSyncClientRuntime.beginInventoryEntityRender();
        try {
            renderManager.renderEntity(entity, x, y, z, yaw, partialTicks, skipDebugBox);
        } finally {
            SoloSyncClientRuntime.endInventoryEntityRender();
            ent.prevRenderYawOffset = prevRenderYawOffset;
            ent.prevRotationYaw = prevRotationYaw;
            ent.prevRotationPitch = prevRotationPitch;
        }
    }
}
