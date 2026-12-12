/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.ai.EntityLookHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.12.2 生物头部转向平滑减速缓停 Mixin。
 */
@Mixin(EntityLookHelper.class)
public abstract class EntityLookHelperMixin {

    @Inject(method = "updateRotation", at = @At("HEAD"), cancellable = true)
    private void solosync$easeHeadRotation(float from, float to, float maxDelta, CallbackInfoReturnable<Float> cir) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.smoothMobHeadRotation) {
            return;
        }
        cir.setReturnValue(MobAnimationMath.stepEasedHeadRotation(from, to, maxDelta, cfg.mobHeadSlowZoneDegrees));
    }
}
