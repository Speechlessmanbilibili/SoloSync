package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.20.1 背包与坐骑物品栏 3D 实体预览丝滑插值修复 Mixin（MC-265935 与 MC-270630）。
 */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {

    @Redirect(
            method = "renderEntityInInventory(Lnet/minecraft/client/gui/GuiGraphics;IIILorg/joml/Quaternionf;Lorg/joml/Quaternionf;Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/systems/RenderSystem;runAsFancy(Ljava/lang/Runnable;)V",
                    remap = false
            )
    )
    private static void solosync$renderInventoryEntitySmoothly(Runnable originalAction,
                                                             GuiGraphics guiGraphics,
                                                             int x, int y, int scale,
                                                             Quaternionf pose,
                                                             @Nullable Quaternionf cameraOrientation,
                                                             LivingEntity entity) {
        if (!SoloSyncConfig.get().smoothInventoryEntityPreview) {
            RenderSystem.runAsFancy(originalAction);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float partialTick = mc.getFrameTime();

        float prevBodyRotO = entity.yBodyRotO;
        float prevYRotO = entity.yRotO;
        float prevXRotO = entity.xRotO;
        entity.yBodyRotO = entity.yBodyRot;
        entity.yRotO = entity.getYRot();
        entity.xRotO = entity.getXRot();
        try {
            EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
            RenderSystem.runAsFancy(() -> dispatcher.render(
                    entity, 0.0D, 0.0D, 0.0D, 0.0F, partialTick,
                    guiGraphics.pose(), guiGraphics.bufferSource(), LightTexture.FULL_BRIGHT
            ));
        } finally {
            entity.yBodyRotO = prevBodyRotO;
            entity.yRotO = prevYRotO;
            entity.xRotO = prevXRotO;
        }
    }
}
