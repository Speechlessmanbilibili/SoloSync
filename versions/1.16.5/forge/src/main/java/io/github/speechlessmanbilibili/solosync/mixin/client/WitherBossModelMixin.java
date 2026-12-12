/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.google.common.collect.ImmutableList;
import io.github.speechlessmanbilibili.solosync.access.WitherHeadRotationAccessor;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.entity.model.WitherModel;
import net.minecraft.client.renderer.model.Model;
import net.minecraft.client.renderer.model.ModelRenderer;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Arrays;

/**
 * 1.16.5 Forge 凋灵模型偏心、尾部对齐及副头左右映射与旋转插值修复 Mixin。
 */
@Mixin(WitherModel.class)
public abstract class WitherBossModelMixin<T extends WitherEntity> {

    @Shadow
    @Final
    private ModelRenderer[] upperBodyParts;

    @Shadow
    @Final
    private ModelRenderer[] heads;

    @Shadow
    @Final
    @Mutable
    private ImmutableList<ModelRenderer> parts;

    /** 记录本模型实例构建时是否已烘焙居中几何，确保运行期热切换开关时尾部与脊柱始终对齐 */
    @Unique
    private boolean solosync$centeredGeometryBaked = false;

    @Inject(method = "<init>(F)V", at = @At("TAIL"))
    private void solosync$recenterBodyAndSideHeads(float scale, CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixWitherModelAndHeads) {
            return;
        }
        this.solosync$centeredGeometryBaked = true;
        Model selfModel = (Model) (Object) this;
        // 胸腔与尾部 X 轴由原版 -2.0 修正为 -1.5，使 3 像素宽脊柱居中对齐于 20 像素宽肩骨
        this.upperBodyParts[1].setPos(-1.5F, 6.9F, -0.5F);

        // 重建左右副头，使 6x6x6 立方体以 (-3, -3, -3) 绕自身中心旋转，并对称放置在 (-9, 3, -1) 与 (9, 3, -1)
        ModelRenderer rightHead = new ModelRenderer(selfModel, 32, 0);
        rightHead.addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F, scale);
        rightHead.setPos(-9.0F, 3.0F, -1.0F);
        this.heads[1] = rightHead;

        ModelRenderer leftHead = new ModelRenderer(selfModel, 32, 0);
        leftHead.addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F, scale);
        leftHead.setPos(9.0F, 3.0F, -1.0F);
        this.heads[2] = leftHead;

        ImmutableList.Builder<ModelRenderer> builder = ImmutableList.builder();
        builder.addAll(Arrays.asList(this.heads));
        builder.addAll(Arrays.asList(this.upperBodyParts));
        this.parts = builder.build();
    }

    @Inject(method = "setupAnim(Lnet/minecraft/entity/boss/WitherEntity;FFFFF)V", at = @At("TAIL"))
    private void solosync$alignTailCenter(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                                          float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!this.solosync$centeredGeometryBaked) {
            return;
        }
        this.upperBodyParts[2].setPos(
                -1.5F,
                6.9F + MathHelper.cos(this.upperBodyParts[1].xRot) * 10.0F,
                -0.5F + MathHelper.sin(this.upperBodyParts[1].xRot) * 10.0F
        );
    }

    @Inject(method = "prepareMobModel(Lnet/minecraft/entity/boss/WitherEntity;FFF)V", at = @At("HEAD"), cancellable = true)
    private void solosync$interpolateSideHeads(T entity, float limbSwing, float limbSwingAmount, float partialTick, CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixWitherModelAndHeads) {
            return;
        }
        ci.cancel();
        // 原版 1.16.5 将左副头数据（index 0）写到了右侧模型（heads[1]），此处同步修正左右映射并补齐帧内插值
        solosync$applyInterpolatedHead(entity, this.heads[2], 0, partialTick);
        solosync$applyInterpolatedHead(entity, this.heads[1], 1, partialTick);
    }

    private static <E extends WitherEntity> void solosync$applyInterpolatedHead(E entity, ModelRenderer part, int headIndex, float partialTick) {
        float currYaw = entity.getHeadYRot(headIndex);
        float currPitch = entity.getHeadXRot(headIndex);
        float prevYaw = currYaw;
        float prevPitch = currPitch;
        if (entity instanceof WitherHeadRotationAccessor) {
            WitherHeadRotationAccessor accessor = (WitherHeadRotationAccessor) entity;
            prevYaw = accessor.solosync$getPrevHeadYRot(headIndex);
            prevPitch = accessor.solosync$getPrevHeadXRot(headIndex);
        }
        part.yRot = MobAnimationMath.computeWitherSideHeadRelativeYawRad(
                prevYaw, currYaw, entity.yBodyRotO, entity.yBodyRot, partialTick
        );
        part.xRot = MobAnimationMath.computeWitherSideHeadPitchRad(prevPitch, currPitch, partialTick);
    }
}
