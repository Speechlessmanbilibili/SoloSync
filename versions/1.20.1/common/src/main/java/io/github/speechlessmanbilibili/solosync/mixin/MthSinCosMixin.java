/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.20.1 三角函数查表防 32 位整数溢出 Mixin（MC-199467 与 MC-245895）。
 * 常规小角度零额外开销，仅在长期存活实体或长途飞行累积导致 |value| > 65536 时走 64 位防溢出查表路径。
 */
@Mixin(Mth.class)
public abstract class MthSinCosMixin {

    @Shadow
    @Final
    private static float[] SIN;

    @Inject(method = "sin", at = @At("HEAD"), cancellable = true)
    private static void solosync$guardSinOverflow(float value, CallbackInfoReturnable<Float> cir) {
        if (Math.abs(value) > MobAnimationMath.TRIG_OVERFLOW_GUARD_THRESHOLD
                && Float.isFinite(value)
                && SoloSyncConfig.get().fixTrigOverflowAnimationFreeze) {
            cir.setReturnValue(SIN[MobAnimationMath.safeSinTableIndex(value)]);
        }
    }

    @Inject(method = "cos", at = @At("HEAD"), cancellable = true)
    private static void solosync$guardCosOverflow(float value, CallbackInfoReturnable<Float> cir) {
        if (Math.abs(value) > MobAnimationMath.TRIG_OVERFLOW_GUARD_THRESHOLD
                && Float.isFinite(value)
                && SoloSyncConfig.get().fixTrigOverflowAnimationFreeze) {
            cir.setReturnValue(SIN[MobAnimationMath.safeCosTableIndex(value)]);
        }
    }
}
