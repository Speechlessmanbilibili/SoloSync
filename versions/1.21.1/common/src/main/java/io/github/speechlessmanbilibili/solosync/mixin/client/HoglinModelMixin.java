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
 * 1.21.1 疣猪兽与僵尸疣猪兽攻击挑头动画平滑插值修复 Mixin（MC-177259）。
 */
@Mixin(HoglinModel.class)
public abstract class HoglinModelMixin {

    /** 疣猪兽常规低头姿势的基准俯仰弧度（约 50 度，与原版 HoglinModel 保持一致） */
    private static final float BASE_HEAD_PITCH_RAD = 0.87266463F;

    /** 疣猪兽顶撞最高点的抬头俯仰弧度（-20 度） */
    private static final float PEAK_HEAD_PITCH_RAD = (float) (-Math.PI / 9.0);

    @Shadow
    @Final
    private ModelPart head;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/Mob;FFFFF)V", at = @At("TAIL"))
    private void solosync$smoothHoglinAttackHead(Mob entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                                                 float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!SoloSyncConfig.get().smoothHoglinAndShulkerAnimations || !(entity instanceof HoglinBase hoglin)) {
            return;
        }
        int remaining = hoglin.getAttackAnimationRemainingTicks();
        if (remaining <= 0) {
            return;
        }
        float partialTick = Mth.clamp(ageInTicks - (float) entity.tickCount, 0.0F, 1.0F);
        float progress = MobAnimationMath.computeSmoothHoglinHeadbuttFactor((float) remaining - partialTick);
        this.head.xRot = Mth.lerp(progress, BASE_HEAD_PITCH_RAD, PEAK_HEAD_PITCH_RAD);
        if (entity.isBaby()) {
            this.head.y = Mth.lerp(progress, 2.0F, 5.0F);
        }
    }
}
