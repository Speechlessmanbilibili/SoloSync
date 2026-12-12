/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.WitherHeadRotationAccessor;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.ModelWither;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 凋灵模型偏心、尾部对齐及副头左右映射与旋转插值修复 Mixin。
 */
@Mixin(ModelWither.class)
public abstract class ModelWitherMixin {

    @Shadow
    @Final
    private ModelRenderer[] upperBodyParts;

    @Shadow
    @Final
    private ModelRenderer[] heads;

    /** 记录本模型实例构建时是否已烘焙居中几何，确保运行期热切换开关时尾部与脊柱始终对齐 */
    @Unique
    private boolean solosync$centeredGeometryBaked = false;

    @Inject(method = "<init>(F)V", at = @At("TAIL"))
    private void solosync$recenterBodyAndSideHeads(float p_i46302_1_, CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixWitherModelAndHeads) {
            return;
        }
        this.solosync$centeredGeometryBaked = true;
        ModelBase selfModel = (ModelBase) (Object) this;
        // 胸腔与尾部 X 轴由原版 -2.0 修正为 -1.5，使 3 像素宽脊柱居中对齐于 20 像素宽肩骨
        this.upperBodyParts[1].setRotationPoint(-1.5F, 6.9F, -0.5F);

        // 重建左右副头，使 6x6x6 立方体以 (-3, -3, -3) 绕自身中心旋转，并对称放置在 (-9, 3, -1) 与 (9, 3, -1)
        ModelRenderer rightHead = new ModelRenderer(selfModel, 32, 0);
        rightHead.addBox(-3.0F, -3.0F, -3.0F, 6, 6, 6, p_i46302_1_);
        rightHead.setRotationPoint(-9.0F, 3.0F, -1.0F);
        this.heads[1] = rightHead;

        ModelRenderer leftHead = new ModelRenderer(selfModel, 32, 0);
        leftHead.addBox(-3.0F, -3.0F, -3.0F, 6, 6, 6, p_i46302_1_);
        leftHead.setRotationPoint(9.0F, 3.0F, -1.0F);
        this.heads[2] = leftHead;
    }

    @Inject(method = "setRotationAngles", at = @At("TAIL"))
    private void solosync$alignTailCenter(float limbSwing, float limbSwingAmount, float ageInTicks,
                                          float netHeadYaw, float headPitch, float scaleFactor,
                                          Entity entityIn, CallbackInfo ci) {
        if (!this.solosync$centeredGeometryBaked) {
            return;
        }
        this.upperBodyParts[2].setRotationPoint(
                -1.5F,
                6.9F + MathHelper.cos(this.upperBodyParts[1].rotateAngleX) * 10.0F,
                -0.5F + MathHelper.sin(this.upperBodyParts[1].rotateAngleX) * 10.0F
        );
    }

    @Inject(method = "setLivingAnimations", at = @At("HEAD"), cancellable = true)
    private void solosync$interpolateSideHeads(EntityLivingBase entitylivingbaseIn, float limbSwing,
                                               float limbSwingAmount, float partialTickTime, CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixWitherModelAndHeads || !(entitylivingbaseIn instanceof EntityWither)) {
            return;
        }
        ci.cancel();
        EntityWither wither = (EntityWither) entitylivingbaseIn;
        // 原版 1.12.2 将左副头数据（index 0）写到了右侧模型（heads[1]），此处同步修正左右映射并补齐帧内插值
        solosync$applyInterpolatedHead(wither, this.heads[2], 0, partialTickTime);
        solosync$applyInterpolatedHead(wither, this.heads[1], 1, partialTickTime);
    }

    private static void solosync$applyInterpolatedHead(EntityWither wither, ModelRenderer part,
                                                       int headIndex, float partialTick) {
        float currYaw = wither.getHeadYRotation(headIndex);
        float currPitch = wither.getHeadXRotation(headIndex);
        float prevYaw = currYaw;
        float prevPitch = currPitch;
        if (wither instanceof WitherHeadRotationAccessor) {
            WitherHeadRotationAccessor accessor = (WitherHeadRotationAccessor) wither;
            prevYaw = accessor.solosync$getPrevHeadYRot(headIndex);
            prevPitch = accessor.solosync$getPrevHeadXRot(headIndex);
        }
        part.rotateAngleY = MobAnimationMath.computeWitherSideHeadRelativeYawRad(
                prevYaw, currYaw, wither.prevRenderYawOffset, wither.renderYawOffset, partialTick
        );
        part.rotateAngleX = MobAnimationMath.computeWitherSideHeadPitchRad(prevPitch, currPitch, partialTick);
    }
}
