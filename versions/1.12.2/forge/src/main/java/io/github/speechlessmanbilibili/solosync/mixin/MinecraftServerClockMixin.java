/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.MinecraftServerClockAccessor;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.12.2 MinecraftServer 调度基准时间补偿与动态前导模式服务端空闲唤醒 Mixin。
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

    @Redirect(
            method = "run",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/lang/Thread;sleep(J)V"
            )
    )
    private void solosync$interruptibleLeadSleep(long sleepMillis) throws InterruptedException {
        MinecraftServer self = (MinecraftServer) (Object) this;
        TickLockstepController controller = TickLockstepController.getInstance();
        if (self.isSinglePlayer() && !self.isDedicatedServer() && controller.isLeadInputActive()) {
            int result = controller.waitServerIdleOrClientInput(sleepMillis);
            if (result == TickLockstepController.SERVER_IDLE_WOKE_FOR_INPUT) {
                // 仅补足跨过 50ms 所需的剩余增量（原版 sleepMillis = max(1, 50 - i)），避免叠加旧余量触发双刻连发
                long nowMs = MinecraftServer.getCurrentTimeMillis();
                this.currentTime = Math.min(this.currentTime, nowMs - Math.max(1L, sleepMillis + 1L));
                return;
            }
            if (result == TickLockstepController.SERVER_IDLE_TIMED_OUT) {
                return;
            }
        }
        Thread.sleep(sleepMillis);
    }
}
