/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.world.entity.ai.control.LookControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 生物头部转向减速缓停 Mixin。
 * 取代原版等速硬刹，当头部接近注视目标时平滑衰减角速度。
 */
@Mixin(LookControl.class)
public abstract class LookControlMixin {

    @Inject(method = "rotateTowards", at = @At("HEAD"), cancellable = true)
    private void solosync$easeHeadRotation(float from, float to, float maxDelta, CallbackInfoReturnable<Float> cir) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.smoothMobHeadRotation) {
            return;
        }
        cir.setReturnValue(MobAnimationMath.stepEasedHeadRotation(from, to, maxDelta, cfg.mobHeadSlowZoneDegrees));
    }
}
