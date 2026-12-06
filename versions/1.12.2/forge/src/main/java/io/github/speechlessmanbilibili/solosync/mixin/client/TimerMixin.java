package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.TimerAccessor;
import io.github.speechlessmanbilibili.solosync.core.PartialTickCalculator;
import net.minecraft.util.Timer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 1.12.2 客户端 Timer 局部刻重算扩展 Mixin。
 */
@Mixin(Timer.class)
public abstract class TimerMixin implements TimerAccessor {

    @Shadow
    public float renderPartialTicks;

    @Shadow
    private long lastSyncSysClock;

    @Shadow
    private float tickLength;

    @Override
    public void solosync$recomputeAfterClientTicks(long nowMillis) {
        long elapsedMs = nowMillis - this.lastSyncSysClock;
        if (elapsedMs <= 0L || this.tickLength <= 0.0f) {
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
    public void solosync$resetPhaseToZero(long nowMillis) {
        this.renderPartialTicks = 0.0f;
        this.lastSyncSysClock = nowMillis;
    }

    @Override
    public void solosync$holdPhaseAtEnd(long nowMillis) {
        this.renderPartialTicks = PartialTickCalculator.MAX_PARTIAL_TICK;
        this.lastSyncSysClock = nowMillis;
    }
}
