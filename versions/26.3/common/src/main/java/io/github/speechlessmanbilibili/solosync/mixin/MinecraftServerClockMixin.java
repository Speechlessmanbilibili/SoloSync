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
 * 26.3 MinecraftServer 调度截止时间补偿与超低延迟模式空闲等待唤醒 Mixin。
 * 在锁步等待客户端消费上一刻后同步推迟 nextTickTimeNanos，防止客户端短暂卡顿反向引发服务端连续追刻；
 * 在超低延迟模式下收到客户端新输入时立即唤醒空闲等待循环、排空已到达的 C2S 输入包任务并实现同刻往返。
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerClockMixin implements MinecraftServerClockAccessor {

    /** 超低延迟唤醒退出 waitUntilNextTick 时单次排空服务端待处理任务的最大步数上限 */
    private static final int MAX_ULL_DRAIN_TASKS = 1024;

    @Shadow
    private long nextTickTimeNanos;

    @Shadow
    protected abstract boolean pollTask();

    @Unique
    private boolean solosync$inWaitUntilNextTick = false;

    @Unique
    private boolean solosync$wokeForUltraLowLatency = false;

    @Override
    public void solosync$compensateTickDeadlineNanos(long waitedNanos) {
        this.solosync$inWaitUntilNextTick = false;
        if (waitedNanos > 0L) {
            this.nextTickTimeNanos += waitedNanos;
        }
    }

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void solosync$clearWaitFlagBeforeTick(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        this.solosync$inWaitUntilNextTick = false;
    }

    @Inject(method = "waitUntilNextTick", at = @At("HEAD"))
    private void solosync$enterWaitUntilNextTick(CallbackInfo ci) {
        this.solosync$inWaitUntilNextTick = true;
        this.solosync$wokeForUltraLowLatency = false;
    }

    @Inject(method = "haveTime", at = @At("HEAD"), cancellable = true)
    private void solosync$wakeOnUltraLowLatencyInput(CallbackInfoReturnable<Boolean> cir) {
        if (!this.solosync$inWaitUntilNextTick) {
            return;
        }
        MinecraftServer self = (MinecraftServer) (Object) this;
        if (self.isSingleplayer() && !self.isPublished()
                && TickLockstepController.getInstance().isUltraLowLatencyServerTickRequested(Util.getNanos())) {
            this.solosync$wokeForUltraLowLatency = true;
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "waitUntilNextTick", at = @At("RETURN"))
    private void solosync$exitWaitUntilNextTick(CallbackInfo ci) {
        this.solosync$inWaitUntilNextTick = false;
        if (this.solosync$wokeForUltraLowLatency) {
            this.solosync$wokeForUltraLowLatency = false;
            int drained = 0;
            while (drained++ < MAX_ULL_DRAIN_TASKS && this.pollTask()) {
            }
            ((MinecraftServer) (Object) this).packetProcessor().processQueuedPackets();
            long nowNanos = Util.getNanos();
            long ahead = this.nextTickTimeNanos - nowNanos;
            if (ahead > 0L && ahead < 500_000_000L) {
                this.nextTickTimeNanos = nowNanos;
            }
        }
    }
}
