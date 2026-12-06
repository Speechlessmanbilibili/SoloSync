package dev.solosync.mixin;

import dev.solosync.access.MinecraftServerClockAccessor;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 1.21.1 MinecraftServer 调度截止时间补偿 Mixin。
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
