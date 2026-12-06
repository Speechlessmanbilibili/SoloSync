package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.DeltaTrackerTimerAccessor;
import io.github.speechlessmanbilibili.solosync.core.PartialTickCalculator;
import it.unimi.dsi.fastutil.floats.FloatUnaryOperator;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 26.1.2 客户端局部刻计时器重算扩展 Mixin。
 * 采用时间守恒整数毫秒步进重算逻辑刻后局部刻，防止浮点截断造成的时钟漂移。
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
