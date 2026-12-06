package dev.solosync.mixin;

import dev.solosync.access.MinecraftServerClockAccessor;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 26.3 MinecraftServer 调度截止时间补偿 Mixin。
 * 在锁步等待客户端消费上一刻后同步推迟 nextTickTimeNanos，防止客户端短暂卡顿反向引发服务端连续追刻。
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerClockMixin implements MinecraftServerClockAccessor {

    @Shadow
    private long nextTickTimeNanos;

    @Override
    public void solosync$compensateTickDeadlineNanos(long waitedNanos) {
        if (waitedNanos > 0L) {
            this.nextTickTimeNanos += waitedNanos;
        }
    }
}
