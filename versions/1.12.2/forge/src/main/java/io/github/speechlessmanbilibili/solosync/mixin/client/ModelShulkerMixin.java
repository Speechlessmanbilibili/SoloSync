/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.ModelShulker;
import net.minecraft.entity.Entity;
import net.minecraft.entity.monster.EntityShulker;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 潜影贝头部旋转帧间平滑插值修复 Mixin（MC-201952）。
 */
@Mixin(ModelShulker.class)
public abstract class ModelShulkerMixin {

    /** 角度制转弧度制换算系数（π / 180） */
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);

    @Shadow
    public ModelRenderer head;

    @Inject(method = "setRotationAngles", at = @At("TAIL"))
    private void solosync$smoothShulkerHeadTurn(float limbSwing, float limbSwingAmount, float ageInTicks,
                                                float netHeadYaw, float headPitch, float scaleFactor,
                                                Entity entityIn, CallbackInfo ci) {
        if (!SoloSyncConfig.get().smoothHoglinAndShulkerAnimations || !(entityIn instanceof EntityShulker)) {
            return;
        }
        EntityShulker shulker = (EntityShulker) entityIn;
        float partialTick = MathHelper.clamp(ageInTicks - (float) shulker.ticksExisted, 0.0F, 1.0F);
        float interpHeadYaw = shulker.prevRotationYawHead
                + MathHelper.wrapDegrees(shulker.rotationYawHead - shulker.prevRotationYawHead) * partialTick;
        float interpBodyYaw = shulker.prevRenderYawOffset
                + MathHelper.wrapDegrees(shulker.renderYawOffset - shulker.prevRenderYawOffset) * partialTick;
        this.head.rotateAngleY = MathHelper.wrapDegrees(interpHeadYaw - 180.0F - interpBodyYaw) * DEG_TO_RAD;
    }
}
