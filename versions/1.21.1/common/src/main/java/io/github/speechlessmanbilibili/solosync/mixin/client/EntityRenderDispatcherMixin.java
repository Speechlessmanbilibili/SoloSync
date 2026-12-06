package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 调试用服务端真实碰撞箱渲染 Mixin。
 * 当单人模式下开启原版碰撞箱显示（F3+B）且配置启用 renderServerHitboxes 时，
 * 同屏绘制内置服务端实体的真实碰撞箱与速度向量，便于直观对比同步精度。
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {

    @Shadow
    private static void renderServerSideHitbox(PoseStack poseStack, Entity entity, MultiBufferSource bufferSource) {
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
            renderServerSideHitbox(poseStack, entity, buffer);
        }
    }
}
