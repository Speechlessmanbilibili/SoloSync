/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.speechlessmanbilibili.solosync.access.GhastSwellAccessor;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.entity.GhastRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Ghast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 恶魂蓄力膨胀渲染 Mixin（MC-165038）。
 */
@Mixin(GhastRenderer.class)
public abstract class GhastRendererMixin {

    /** 蓄力进度低于该阈值时视为未蓄力，跳过多余矩阵缩放 */
    private static final float MIN_VISIBLE_CHARGE = 0.0001f;

    @Inject(method = "scale(Lnet/minecraft/world/entity/monster/Ghast;Lcom/mojang/blaze3d/vertex/PoseStack;F)V", at = @At("TAIL"))
    private void solosync$applyGhastSwellScale(Ghast ghast, PoseStack poseStack, float partialTick, CallbackInfo ci) {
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
        float interpolated = Mth.lerp(partialTick, swell.solosync$getPrevChargeProgress(), swell.solosync$getChargeProgress());
        if (interpolated <= MIN_VISIBLE_CHARGE) {
            return;
        }
        float[] factors = MobAnimationMath.computeGhastScaleFactors(interpolated, cfg.ghastSwellStyle);
        poseStack.scale(factors[0], factors[1], factors[0]);
    }
}
