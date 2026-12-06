package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.DeltaTrackerTimerAccessor;
import io.github.speechlessmanbilibili.solosync.core.PartialTickCalculator;
import it.unimi.dsi.fastutil.floats.FloatUnaryOperator;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 1.21.1 客户端局部刻计时器扩展 Mixin。
 * 在执行完客户端逻辑刻后依据最新毫秒时间戳做严格时间守恒重算，
 * 消除执行逻辑刻的帧按“过去时刻”绘制导致的微抖动，同时杜绝长期时钟漂移。
 */
@Mixin(DeltaTracker.Timer.class)
public abstract class DeltaTrackerTimerMixin implements DeltaTrackerTimerAccessor {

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

    @Override
    public void solosync$recomputeAfterClientTicks(long nowMillis) {
        if (this.paused || this.frozen) {
            return;
        }
        long elapsedMs = nowMillis - this.lastMs;
        if (elapsedMs <= 0L) {
            return;
        }
        float effectiveMspt = this.targetMsptProvider.apply(this.msPerTick);
        PartialTickCalculator.TimeConservingUpdate update =
                PartialTickCalculator.computeTimeConservingUpdate(this.deltaTickResidual, elapsedMs, effectiveMspt);
        if (update.consumedMs > 0L) {
            this.deltaTickResidual = update.updatedPartial;
            this.lastMs += update.consumedMs;
        }
    }

    @Override
    public void solosync$resetPhaseToZero(long nowMillis) {
        if (this.paused || this.frozen) {
            return;
        }
        this.deltaTickResidual = 0.0f;
        this.lastMs = nowMillis;
    }

    @Override
    public void solosync$holdPhaseAtEnd(long nowMillis) {
        if (this.paused || this.frozen) {
            return;
        }
        this.deltaTickResidual = PartialTickCalculator.MAX_PARTIAL_TICK;
        this.lastMs = nowMillis;
    }
}
