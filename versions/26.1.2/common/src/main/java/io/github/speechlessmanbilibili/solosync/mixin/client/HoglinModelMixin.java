/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.HoglinRenderStateAccessor;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.model.monster.hoglin.HoglinModel;
import net.minecraft.client.renderer.entity.state.HoglinRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1.2 疣猪兽攻击挑头动画浮点插值应用 Mixin（MC-177259）。
 */
@Mixin(HoglinModel.class)
public abstract class HoglinModelMixin {

    @Shadow
    protected abstract void animateHeadbutt(float headbuttLerpFactor);

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HoglinRenderState;)V", at = @At("TAIL"))
    private void solosync$applySmoothHeadbutt(HoglinRenderState state, CallbackInfo ci) {
        if (!SoloSyncConfig.get().smoothHoglinAndShulkerAnimations || state.attackAnimationRemainingTicks <= 0) {
            return;
        }
        if (!(state instanceof HoglinRenderStateAccessor accessor)) {
            return;
        }
        float smoothRemaining = accessor.solosync$getSmoothAttackRemainingTicks();
        float smoothFactor = MobAnimationMath.computeSmoothHoglinHeadbuttFactor(smoothRemaining);
        this.animateHeadbutt(smoothFactor);
    }
}
