/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.speechlessmanbilibili.solosync.access.GhastRenderStateAccessor;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1.2 恶魂蓄力膨胀渲染缩放应用 Mixin（MC-165038）。
 * 仅作用于 GhastRenderState，与独立的 HappyGhastRenderState 天然完全隔离。
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {

    /** 蓄力进度低于该阈值时视为未蓄力，跳过多余矩阵缩放 */
    private static final float MIN_VISIBLE_CHARGE = 0.0001f;

    @Inject(method = "scale", at = @At("TAIL"))
    private void solosync$applyGhastSwellScale(LivingEntityRenderState state, PoseStack poseStack, CallbackInfo ci) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.ghastChargeSwellAnimation || !(state instanceof GhastRenderStateAccessor accessor)) {
            return;
        }
        float charge = accessor.solosync$getChargeProgress();
        if (charge <= MIN_VISIBLE_CHARGE) {
            return;
        }
        float[] factors = MobAnimationMath.computeGhastScaleFactors(charge, cfg.ghastSwellStyle);
        poseStack.scale(factors[0], factors[1], factors[0]);
    }
}
