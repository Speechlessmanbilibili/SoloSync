/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.DeltaTrackerTimerAccessor;
import io.github.speechlessmanbilibili.solosync.core.PartialTickCalculator;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import it.unimi.dsi.fastutil.floats.FloatUnaryOperator;
import net.minecraft.client.DeltaTracker;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.4 客户端局部刻计时器纳秒级锁相与重算扩展 Mixin。
 * 在高刷屏上以纳秒精度推进局部刻，并在锁步消费新刻时连续对齐服务端相位锚点，消除速度锯齿与整毫秒截断抖动。
 */
@Mixin(DeltaTracker.Timer.class)
public abstract class DeltaTrackerTimerMixin implements DeltaTrackerTimerAccessor {

    /** 单帧纳秒差值安全上限（1 秒），超过此值说明发生长阻塞或系统休眠，回落原版推进逻辑 */
    private static final long MAX_SAFE_FRAME_NANOS = 1_000_000_000L;

    @Shadow
    private float deltaTicks;

    @Shadow
    private float deltaTickResidual;

    @Shadow
    private long lastMs;

    @Shadow
    @Final
    private float msPerTick;

    @Shadow
    @Final
    private FloatUnaryOperator targetMsptProvider;

    @Shadow
    private boolean paused;

    @Shadow
    private boolean frozen;

    @Unique
    private long solosync$lastNanos = 0L;

    @Unique
    private boolean solosync$hasLastNanos = false;

    @Inject(method = "advanceGameTime", at = @At("HEAD"), cancellable = true)
    private void solosync$advanceGameTimeNanos(long currentMs, CallbackInfoReturnable<Integer> cir) {
        if (!SoloSyncConfig.get().nanosecondPhaseLockedTimer) {
            this.solosync$hasLastNanos = false;
            return;
        }
        long nowNanos = Util.getNanos();
        if (this.solosync$hasLastNanos) {
            long elapsedNanos = nowNanos - this.solosync$lastNanos;
            if (elapsedNanos >= 0L && elapsedNanos <= MAX_SAFE_FRAME_NANOS) {
                float effectiveMspt = this.targetMsptProvider.apply(this.msPerTick);
                if (effectiveMspt > 0.0f && Float.isFinite(effectiveMspt)) {
                    this.deltaTicks = (float) ((double) elapsedNanos / ((double) effectiveMspt * 1_000_000.0));
                    this.lastMs = currentMs;
                    this.solosync$lastNanos = nowNanos;
                    this.deltaTickResidual += this.deltaTicks;
                    int ticks = (int) this.deltaTickResidual;
                    this.deltaTickResidual -= ticks;
                    cir.setReturnValue(ticks);
                    return;
                }
            }
        }
        this.solosync$lastNanos = nowNanos;
        this.solosync$hasLastNanos = true;
    }

    @Override
    public void solosync$recomputeAfterClientTicks(long nowNanos, long nowMillis) {
        if (this.paused || this.frozen) {
            return;
        }
        float effectiveMspt = this.targetMsptProvider.apply(this.msPerTick);
        if (SoloSyncConfig.get().nanosecondPhaseLockedTimer && this.solosync$hasLastNanos) {
            long elapsedNanos = nowNanos - this.solosync$lastNanos;
            if (elapsedNanos <= 0L) {
                return;
            }
            PartialTickCalculator.NanoTimeConservingUpdate update =
                    PartialTickCalculator.computeTimeConservingUpdateNanos(this.deltaTickResidual, elapsedNanos, effectiveMspt);
            if (update.consumedNanos > 0L) {
                this.deltaTickResidual = update.updatedPartial;
                this.solosync$lastNanos += update.consumedNanos;
                this.lastMs = nowMillis;
            }
            return;
        }
        long elapsedMs = nowMillis - this.lastMs;
        if (elapsedMs <= 0L) {
            return;
        }
        PartialTickCalculator.TimeConservingUpdate update =
                PartialTickCalculator.computeTimeConservingUpdate(this.deltaTickResidual, elapsedMs, effectiveMspt);
        if (update.consumedMs > 0L) {
            this.deltaTickResidual = update.updatedPartial;
            this.lastMs += update.consumedMs;
        }
    }

    @Override
    public void solosync$alignPhase(float targetPartialTick, long nowNanos, long nowMillis) {
        if (this.paused || this.frozen) {
            return;
        }
        this.deltaTickResidual = PartialTickCalculator.clampPartialTick(targetPartialTick);
        this.solosync$lastNanos = nowNanos;
        this.solosync$hasLastNanos = true;
        this.lastMs = nowMillis;
    }

    @Override
    public void solosync$holdPhaseAtEnd(float targetPartialTick, long nowNanos, long nowMillis) {
        if (this.paused || this.frozen) {
            return;
        }
        this.deltaTickResidual = PartialTickCalculator.clampPartialTick(targetPartialTick);
        this.solosync$lastNanos = nowNanos;
        this.solosync$hasLastNanos = true;
        this.lastMs = nowMillis;
    }
}
