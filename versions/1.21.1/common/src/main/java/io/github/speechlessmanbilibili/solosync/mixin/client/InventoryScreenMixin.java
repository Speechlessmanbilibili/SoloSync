/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.21.1 背包、创造栏与坐骑物品栏 3D 实体预览平滑插值修复 Mixin（MC-265935 与 MC-270630）。
 * 完整放行原版 originalAction 以兼容其他注入物品栏预览的模组，仅通过嵌套深度标记交由实体渲染调度器替换真实局部刻。
 */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {

    @Redirect(
            method = "renderEntityInInventory(Lnet/minecraft/client/gui/GuiGraphics;FFFLorg/joml/Vector3f;Lorg/joml/Quaternionf;Lorg/joml/Quaternionf;Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/systems/RenderSystem;runAsFancy(Ljava/lang/Runnable;)V",
                    remap = false
            )
    )
    private static void solosync$renderInventoryEntitySmoothly(Runnable originalAction,
                                                             GuiGraphics guiGraphics,
                                                             float x, float y, float scale,
                                                             Vector3f translate, Quaternionf pose,
                                                             @Nullable Quaternionf cameraOrientation,
                                                             LivingEntity entity) {
        if (!SoloSyncConfig.get().smoothInventoryEntityPreview) {
            RenderSystem.runAsFancy(originalAction);
            return;
        }
        float prevBodyRotO = entity.yBodyRotO;
        float prevYRotO = entity.yRotO;
        float prevXRotO = entity.xRotO;
        entity.yBodyRotO = entity.yBodyRot;
        entity.yRotO = entity.getYRot();
        entity.xRotO = entity.getXRot();
        SoloSyncClientRuntime.beginInventoryEntityRender();
        try {
            RenderSystem.runAsFancy(originalAction);
        } finally {
            SoloSyncClientRuntime.endInventoryEntityRender();
            entity.yBodyRotO = prevBodyRotO;
            entity.yRotO = prevYRotO;
            entity.xRotO = prevXRotO;
        }
    }
}
