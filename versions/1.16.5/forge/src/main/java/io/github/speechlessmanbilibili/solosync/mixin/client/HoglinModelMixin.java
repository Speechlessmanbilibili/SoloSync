/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.entity.model.BoarModel;
import net.minecraft.client.renderer.model.ModelRenderer;
import net.minecraft.entity.MobEntity;
import net.minecraft.entity.monster.IFlinging;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Forge 疣猪兽与僵尸疣猪兽攻击挑头动画平滑插值修复 Mixin（MC-177259）。
 */
@Mixin(BoarModel.class)
public abstract class HoglinModelMixin {

    /** 疣猪兽默认低头俯仰角（约 50 度，与原版基准角一致） */
    private static final float REST_HEAD_PITCH_RAD = 0.87266463F;

    /** 疣猪兽攻击挑头峰值仰角（约 -20 度） */
    private static final float PEAK_HEAD_PITCH_RAD = (float) (-Math.PI / 9.0);

    /** 幼年疣猪兽默认头部 Y 轴偏移 */
    private static final float BABY_HEAD_REST_Y = 2.0F;

    /** 幼年疣猪兽攻击挑头峰值头部 Y 轴偏移 */
    private static final float BABY_HEAD_PEAK_Y = 5.0F;

    @Shadow
    @Final
    private ModelRenderer head;

    @Inject(method = "setupAnim(Lnet/minecraft/entity/MobEntity;FFFFF)V", at = @At("TAIL"))
    private void solosync$smoothHoglinAttackHead(MobEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                                                 float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!SoloSyncConfig.get().smoothHoglinAndShulkerAnimations || !(entity instanceof IFlinging)) {
            return;
        }
        IFlinging hoglin = (IFlinging) entity;
        int remaining = hoglin.getAttackAnimationRemainingTicks();
        if (remaining <= 0) {
            return;
        }
        float partialTick = MathHelper.clamp(ageInTicks - (float) entity.tickCount, 0.0F, 1.0F);
        float smoothRemaining = Math.max(0.0F, (float) remaining - partialTick);
        float progress = MobAnimationMath.computeSmoothHoglinHeadbuttFactor(smoothRemaining);
        this.head.xRot = MathHelper.lerp(progress, REST_HEAD_PITCH_RAD, PEAK_HEAD_PITCH_RAD);
        if (entity.isBaby()) {
            this.head.y = MathHelper.lerp(progress, BABY_HEAD_REST_Y, BABY_HEAD_PEAK_Y);
        }
    }
}
