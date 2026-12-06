package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.TimerAccessor;
import io.github.speechlessmanbilibili.solosync.core.PartialTickCalculator;
import net.minecraft.util.Timer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 1.16.5 Forge 客户端 Timer 局部刻重算扩展 Mixin。
 */
@Mixin(Timer.class)
public abstract class TimerMixin implements TimerAccessor {

    @Shadow
    public float partialTick;

    @Shadow
    private long lastMs;

    @Shadow
    @Final
    private float msPerTick;

    @Override
    public void solosync$recomputeAfterClientTicks(long nowMillis) {
        long elapsedMs = nowMillis - this.lastMs;
        if (elapsedMs <= 0L || this.msPerTick <= 0.0f) {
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
    public void solosync$resetPhaseToZero(long nowMillis) {
        this.partialTick = 0.0f;
        this.lastMs = nowMillis;
    }

    @Override
    public void solosync$holdPhaseAtEnd(long nowMillis) {
        this.partialTick = PartialTickCalculator.MAX_PARTIAL_TICK;
        this.lastMs = nowMillis;
    }
}
