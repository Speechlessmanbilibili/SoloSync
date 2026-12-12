/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.TimerAccessor;
import io.github.speechlessmanbilibili.solosync.core.PartialTickCalculator;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.Util;
import net.minecraft.client.Timer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.20.1 客户端 Timer 纳秒级锁相与局部刻重算扩展 Mixin。
 */
@Mixin(Timer.class)
public abstract class TimerMixin implements TimerAccessor {

    /** 单帧最大纳秒步长保护阈值（1 秒），避免休眠唤醒或调试断点产生异常溢出 */
    private static final long MAX_SAFE_FRAME_NANOS = 1_000_000_000L;

    @Shadow
    public float partialTick;

    @Shadow
    public float tickDelta;

    @Shadow
    private long lastMs;

    @Shadow
    @Final
    private float msPerTick;

    @Unique
    private long solosync$lastNanos = 0L;

    @Unique
    private boolean solosync$hasLastNanos = false;

    @Inject(method = "advanceTime", at = @At("HEAD"), cancellable = true)
    private void solosync$advanceTimeNanos(long currentMs, CallbackInfoReturnable<Integer> cir) {
        if (!SoloSyncConfig.get().nanosecondPhaseLockedTimer) {
            this.solosync$hasLastNanos = false;
            return;
        }
        long nowNanos = Util.getNanos();
        if (this.solosync$hasLastNanos) {
            long elapsedNanos = nowNanos - this.solosync$lastNanos;
            if (elapsedNanos >= 0L && elapsedNanos <= MAX_SAFE_FRAME_NANOS && this.msPerTick > 0.0f) {
                this.tickDelta = (float) ((double) elapsedNanos / ((double) this.msPerTick * 1_000_000.0));
                this.lastMs = currentMs;
                this.solosync$lastNanos = nowNanos;
                this.partialTick += this.tickDelta;
                int ticks = (int) this.partialTick;
                this.partialTick -= ticks;
                cir.setReturnValue(ticks);
                return;
            }
        }
        this.solosync$lastNanos = nowNanos;
        this.solosync$hasLastNanos = true;
    }

    @Override
    public void solosync$recomputeAfterClientTicks(long nowNanos, long nowMillis) {
        if (this.msPerTick <= 0.0f) {
            return;
        }
        if (SoloSyncConfig.get().nanosecondPhaseLockedTimer && this.solosync$hasLastNanos) {
            long elapsedNanos = nowNanos - this.solosync$lastNanos;
            if (elapsedNanos <= 0L) {
                return;
            }
            PartialTickCalculator.NanoTimeConservingUpdate update =
                    PartialTickCalculator.computeTimeConservingUpdateNanos(this.partialTick, elapsedNanos, this.msPerTick);
            if (update.consumedNanos > 0L) {
                this.partialTick = update.updatedPartial;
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
                PartialTickCalculator.computeTimeConservingUpdate(this.partialTick, elapsedMs, this.msPerTick);
        if (update.consumedMs > 0L) {
            this.partialTick = update.updatedPartial;
            this.lastMs += update.consumedMs;
        }
    }

    @Override
    public void solosync$alignPhase(float targetPartialTick, long nowNanos, long nowMillis) {
        this.partialTick = PartialTickCalculator.clampPartialTick(targetPartialTick);
        this.solosync$lastNanos = nowNanos;
        this.solosync$hasLastNanos = true;
        this.lastMs = nowMillis;
    }

    @Override
    public void solosync$holdPhaseAtEnd(float targetPartialTick, long nowNanos, long nowMillis) {
        this.partialTick = PartialTickCalculator.clampPartialTick(targetPartialTick);
        this.solosync$lastNanos = nowNanos;
        this.solosync$hasLastNanos = true;
        this.lastMs = nowMillis;
    }
}
