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
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BooleanSupplier;

/**
 * 1.16.5 Forge MinecraftServer 调度截止时间补偿与动态前导模式空闲等待唤醒 Mixin。
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerClockMixin implements MinecraftServerClockAccessor {

    /** 动态前导唤醒退出 waitUntilNextTick 时单次排空服务端待处理任务的最大步数上限，防止自产任务死循环 */
    private static final int MAX_LEAD_DRAIN_TASKS = 1024;

    @Shadow
    protected long nextTickTime;

    @Shadow
    protected abstract boolean pollTask();

    @Unique
    private long solosync$pendingCompensateNanos = 0L;

    @Unique
    private boolean solosync$inWaitUntilNextTick = false;

    @Unique
    private boolean solosync$wokeForLeadInput = false;

    @Override
    public void solosync$compensateTickDeadlineNanos(long waitedNanos) {
        this.solosync$inWaitUntilNextTick = false;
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

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void solosync$clearWaitFlagBeforeTick(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        this.solosync$inWaitUntilNextTick = false;
    }

    @Inject(method = "waitUntilNextTick", at = @At("HEAD"))
    private void solosync$enterWaitUntilNextTick(CallbackInfo ci) {
        this.solosync$inWaitUntilNextTick = true;
        this.solosync$wokeForLeadInput = false;
    }

    @Inject(method = "haveTime", at = @At("HEAD"), cancellable = true)
    private void solosync$wakeOnLeadInput(CallbackInfoReturnable<Boolean> cir) {
        if (!this.solosync$inWaitUntilNextTick) {
            return;
        }
        MinecraftServer self = (MinecraftServer) (Object) this;
        if (self.isSingleplayer() && !self.isPublished()
                && TickLockstepController.getInstance().isLeadServerTickRequested(Util.getNanos())) {
            this.solosync$wokeForLeadInput = true;
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "waitUntilNextTick", at = @At("RETURN"))
    private void solosync$exitWaitUntilNextTick(CallbackInfo ci) {
        this.solosync$inWaitUntilNextTick = false;
        if (this.solosync$wokeForLeadInput) {
            this.solosync$wokeForLeadInput = false;
            // 提前退出 managedBlock 后主动排空客户端刚刚投递进来的 C2S 输入包任务，确保本刻 tickServer() 立刻吃进新输入
            int drained = 0;
            while (drained++ < MAX_LEAD_DRAIN_TASKS && this.pollTask()) {
            }
            long nowMs = Util.getMillis();
            long ahead = this.nextTickTime - nowMs;
            if (ahead > 0L && ahead < 500L) {
                this.nextTickTime = nowMs;
            }
        }
    }
}
