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
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.21.1 背包、创造栏与坐骑物品栏 3D 实体预览平滑插值修复 Mixin（MC-265935 与 MC-270630）。
 * 替换原版写死的 1.0F 局部刻为当前帧真实局部刻，并在渲染期间同步对齐上一刻旋转角防止拖拽预览歪斜。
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
        Minecraft mc = Minecraft.getInstance();
        boolean ignoreFreeze = entity.level() == null || !entity.level().tickRateManager().isEntityFrozen(entity);
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(ignoreFreeze);

        float prevBodyRotO = entity.yBodyRotO;
        float prevYRotO = entity.yRotO;
        float prevXRotO = entity.xRotO;
        entity.yBodyRotO = entity.yBodyRot;
        entity.yRotO = entity.getYRot();
        entity.xRotO = entity.getXRot();
        try {
            EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
            // 使用 LightTexture.FULL_BRIGHT（15728880）保证物品栏 3D 预览实体满亮显示，与原版完全一致
            RenderSystem.runAsFancy(() -> dispatcher.render(
                    entity, 0.0, 0.0, 0.0, 0.0F, partialTick,
                    guiGraphics.pose(), guiGraphics.bufferSource(), LightTexture.FULL_BRIGHT
            ));
        } finally {
            entity.yBodyRotO = prevBodyRotO;
            entity.yRotO = prevYRotO;
            entity.xRotO = prevXRotO;
        }
    }
}
