/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.GhastSwellAccessor;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderGhast;
import net.minecraft.entity.monster.EntityGhast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 恶魂蓄力膨胀渲染 Mixin（MC-165038）。
 */
@Mixin(RenderGhast.class)
public abstract class RenderGhastMixin {

    /** 蓄力进度低于该阈值时视为未蓄力，跳过多余矩阵缩放 */
    private static final float MIN_VISIBLE_CHARGE = 0.0001f;

    @Inject(method = "preRenderCallback(Lnet/minecraft/entity/monster/EntityGhast;F)V", at = @At("TAIL"))
    private void solosync$applyGhastSwellScale(EntityGhast ghast, float partialTickTime, CallbackInfo ci) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.ghastChargeSwellAnimation) {
            return;
        }
        if (ghast.getClass().getSimpleName().contains("HappyGhast")) {
            return;
        }
        if (!(ghast instanceof GhastSwellAccessor)) {
            return;
        }
        GhastSwellAccessor swell = (GhastSwellAccessor) ghast;
        float prev = swell.solosync$getPrevChargeProgress();
        float curr = swell.solosync$getChargeProgress();
        float interpolated = prev + (curr - prev) * partialTickTime;
        if (interpolated <= MIN_VISIBLE_CHARGE) {
            return;
        }
        float[] factors = MobAnimationMath.computeGhastScaleFactors(interpolated, cfg.ghastSwellStyle);
        GlStateManager.scale(factors[0], factors[1], factors[0]);
    }
}
