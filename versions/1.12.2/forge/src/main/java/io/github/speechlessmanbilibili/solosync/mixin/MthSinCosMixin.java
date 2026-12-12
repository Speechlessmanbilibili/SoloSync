/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.12.2 三角函数查表防 32 位整数溢出 Mixin（MC-199467 与 MC-245895）。
 */
@Mixin(MathHelper.class)
public abstract class MthSinCosMixin {

    @Shadow
    @Final
    private static float[] SIN_TABLE;

    @Inject(method = "sin", at = @At("HEAD"), cancellable = true)
    private static void solosync$guardSinOverflow(float value, CallbackInfoReturnable<Float> cir) {
        if (Math.abs(value) > MobAnimationMath.TRIG_OVERFLOW_GUARD_THRESHOLD
                && Float.isFinite(value)
                && SoloSyncConfig.get().fixTrigOverflowAnimationFreeze) {
            cir.setReturnValue(SIN_TABLE[MobAnimationMath.safeSinTableIndex(value)]);
        }
    }

    @Inject(method = "cos", at = @At("HEAD"), cancellable = true)
    private static void solosync$guardCosOverflow(float value, CallbackInfoReturnable<Float> cir) {
        if (Math.abs(value) > MobAnimationMath.TRIG_OVERFLOW_GUARD_THRESHOLD
                && Float.isFinite(value)
                && SoloSyncConfig.get().fixTrigOverflowAnimationFreeze) {
            cir.setReturnValue(SIN_TABLE[MobAnimationMath.safeCosTableIndex(value)]);
        }
    }
}
