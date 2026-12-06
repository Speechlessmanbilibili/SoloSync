package dev.solosync.mixin;

import dev.solosync.access.MinecraftServerClockAccessor;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * 1.16.5 MinecraftServer 调度截止时间补偿 Mixin。
 * 1.16.5 原版调度时间戳 nextTickTime 采用毫秒精度，内部保留亚毫秒余数防止短等待截断漂移。
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerClockMixin implements MinecraftServerClockAccessor {

    @Shadow
    private long nextTickTime;

    @Unique
    private long solosync$pendingCompensateNanos = 0L;

    @Override
    public void solosync$compensateTickDeadlineNanos(long waitedNanos) {
        if (waitedNanos <= 0L) {
            return;
        }
        this.solosync$pendingCompensateNanos += waitedNanos;
        long waitedMs = this.solosync$pendingCompensateNanos / 1_000_000L;
        if (waitedMs > 0L) {
            this.nextTickTime += waitedMs;
            this.solosync$pendingCompensateNanos -= waitedMs * 1_000_000L;
        }
    }
}
