package dev.solosync.mixin;

import dev.solosync.access.MinecraftServerClockAccessor;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * 1.12.2 MinecraftServer 调度基准时间补偿 Mixin。
 * 1.12.2 服务端主循环使用毫秒字段 currentTime 追踪累计时间，内部保留亚毫秒余数避免截断漂移。
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerClockMixin implements MinecraftServerClockAccessor {

    @Shadow
    protected long currentTime;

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
            // 1.12.2 的 currentTime 记录上一轮循环的过去墙钟时间，推进时须以当前墙钟封顶避免触发“Time ran backwards!”警告
            long nowMs = MinecraftServer.getCurrentTimeMillis();
            this.currentTime = Math.min(this.currentTime + waitedMs, Math.max(this.currentTime, nowMs));
            this.solosync$pendingCompensateNanos -= waitedMs * 1_000_000L;
        }
    }
}
