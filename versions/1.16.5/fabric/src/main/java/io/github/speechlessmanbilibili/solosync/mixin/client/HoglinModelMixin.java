/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.model.HoglinModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.hoglin.HoglinBase;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 疣猪兽与僵尸疣猪兽攻击挑头动画平滑插值修复 Mixin（MC-177259）。
 */
@Mixin(HoglinModel.class)
public abstract class HoglinModelMixin {

    /** 疣猪兽默认低头俯仰角（约 50 度，与原版 HoglinModel 基准角一致） */
    private static final float REST_HEAD_PITCH_RAD = 0.87266463F;

    /** 疣猪兽攻击挑头峰值仰角（约 -20 度） */
    private static final float PEAK_HEAD_PITCH_RAD = (float) (-Math.PI / 9.0);

    /** 幼年疣猪兽默认头部 Y 轴偏移 */
    private static final float BABY_HEAD_REST_Y = 2.0F;

    /** 幼年疣猪兽攻击挑头峰值头部 Y 轴偏移 */
    private static final float BABY_HEAD_PEAK_Y = 5.0F;

    @Shadow
    @Final
    private ModelPart head;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/Mob;FFFFF)V", at = @At("TAIL"))
    private void solosync$smoothHoglinAttackHead(Mob entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                                                 float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!SoloSyncConfig.get().smoothHoglinAndShulkerAnimations || !(entity instanceof HoglinBase)) {
            return;
        }
        HoglinBase hoglin = (HoglinBase) entity;
        int remaining = hoglin.getAttackAnimationRemainingTicks();
        if (remaining <= 0) {
            return;
        }
        float partialTick = Mth.clamp(ageInTicks - (float) entity.tickCount, 0.0F, 1.0F);
        float smoothRemaining = Math.max(0.0F, (float) remaining - partialTick);
        float progress = MobAnimationMath.computeSmoothHoglinHeadbuttFactor(smoothRemaining);
        this.head.xRot = Mth.lerp(progress, REST_HEAD_PITCH_RAD, PEAK_HEAD_PITCH_RAD);
        if (entity.isBaby()) {
            this.head.y = Mth.lerp(progress, BABY_HEAD_REST_Y, BABY_HEAD_PEAK_Y);
        }
    }
}
