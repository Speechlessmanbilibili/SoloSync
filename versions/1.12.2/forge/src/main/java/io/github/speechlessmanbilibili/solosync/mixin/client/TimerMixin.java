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
import net.minecraft.client.Minecraft;
import net.minecraft.util.Timer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 客户端 Timer 纳秒级锁相与局部刻重算扩展 Mixin。
 */
@Mixin(Timer.class)
public abstract class TimerMixin implements TimerAccessor {

    /** 单帧最大纳秒步长保护阈值（1 秒） */
    private static final long MAX_SAFE_FRAME_NANOS = 1_000_000_000L;

    @Shadow
    public int elapsedTicks;

    @Shadow
    public float renderPartialTicks;

    @Shadow
    public float elapsedPartialTicks;

    @Shadow
    private long lastSyncSysClock;

    @Shadow
    private float tickLength;

    @Unique
    private long solosync$lastNanos = 0L;

    @Unique
    private boolean solosync$hasLastNanos = false;

    @Inject(method = "updateTimer", at = @At("HEAD"), cancellable = true)
    private void solosync$updateTimerNanos(CallbackInfo ci) {
        if (!SoloSyncConfig.get().nanosecondPhaseLockedTimer) {
            this.solosync$hasLastNanos = false;
            return;
        }
        long nowNanos = System.nanoTime();
        long currentMs = Minecraft.getSystemTime();
        if (this.solosync$hasLastNanos) {
            long elapsedNanos = nowNanos - this.solosync$lastNanos;
            if (elapsedNanos >= 0L && elapsedNanos <= MAX_SAFE_FRAME_NANOS && this.tickLength > 0.0f) {
                this.elapsedPartialTicks = (float) ((double) elapsedNanos / ((double) this.tickLength * 1_000_000.0));
                this.lastSyncSysClock = currentMs;
                this.solosync$lastNanos = nowNanos;
                this.renderPartialTicks += this.elapsedPartialTicks;
                this.elapsedTicks = (int) this.renderPartialTicks;
                this.renderPartialTicks -= (float) this.elapsedTicks;
                ci.cancel();
                return;
            }
        }
        this.solosync$lastNanos = nowNanos;
        this.solosync$hasLastNanos = true;
    }

    @Override
    public void solosync$recomputeAfterClientTicks(long nowNanos, long nowMillis) {
        if (this.tickLength <= 0.0f) {
            return;
        }
        if (SoloSyncConfig.get().nanosecondPhaseLockedTimer && this.solosync$hasLastNanos) {
            long elapsedNanos = nowNanos - this.solosync$lastNanos;
            if (elapsedNanos <= 0L) {
                return;
            }
            PartialTickCalculator.NanoTimeConservingUpdate update =
                    PartialTickCalculator.computeTimeConservingUpdateNanos(this.renderPartialTicks, elapsedNanos, this.tickLength);
            if (update.consumedNanos > 0L) {
                this.renderPartialTicks = update.updatedPartial;
                this.solosync$lastNanos += update.consumedNanos;
                this.lastSyncSysClock = nowMillis;
            }
            return;
        }
        long elapsedMs = nowMillis - this.lastSyncSysClock;
        if (elapsedMs <= 0L) {
            return;
        }
        PartialTickCalculator.TimeConservingUpdate update =
                PartialTickCalculator.computeTimeConservingUpdate(this.renderPartialTicks, elapsedMs, this.tickLength);
        if (update.consumedMs > 0L) {
            this.renderPartialTicks = update.updatedPartial;
            this.lastSyncSysClock += update.consumedMs;
        }
    }

    @Override
    public void solosync$alignPhase(float targetPartialTick, long nowNanos, long nowMillis) {
        this.renderPartialTicks = PartialTickCalculator.clampPartialTick(targetPartialTick);
        this.solosync$lastNanos = nowNanos;
        this.solosync$hasLastNanos = true;
        this.lastSyncSysClock = nowMillis;
    }

    @Override
    public void solosync$holdPhaseAtEnd(float targetPartialTick, long nowNanos, long nowMillis) {
        this.renderPartialTicks = PartialTickCalculator.clampPartialTick(targetPartialTick);
        this.solosync$lastNanos = nowNanos;
        this.solosync$hasLastNanos = true;
        this.lastSyncSysClock = nowMillis;
    }
}
