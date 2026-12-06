package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.DeltaTrackerTimerAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.3 客户端主循环调度 Mixin。
 * 负责纳秒锁相客户端刻协同、刻前排包、renderFrame 前冻结态提前刷新（MC-311292 与 MC-311328）及刻后局部刻重算。
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {

    @Shadow
    @Final
    private DeltaTracker.Timer deltaTracker;

    @Shadow
    @Nullable
    public ClientLevel level;

    @Shadow
    private volatile boolean pause;

    @Invoker("isLevelRunningNormally")
    protected abstract boolean solosync$isLevelRunningNormally();

    @Unique
    private boolean solosync$ranClientTickThisFrame = false;

    @Redirect(
            method = "runTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/DeltaTracker$Timer;advanceGameTime(J)I"
            )
    )
    private int solosync$coordinateClientTickBudget(DeltaTracker.Timer timerInstance, long nowMillis) {
        this.solosync$ranClientTickThisFrame = false;
        int vanillaTicks = timerInstance.advanceGameTime(nowMillis);
        if (!SoloSyncClientRuntime.isLocalSingleplayer()) {
            return vanillaTicks;
        }
        long nowNanos = Util.getNanos();
        TickLockstepController.ClientTickSchedule schedule = TickLockstepController.getInstance().coordinateClientTick(
                vanillaTicks, this.pause, this.solosync$isLevelEffectivelyFrozen(), nowNanos
        );
        if (timerInstance instanceof DeltaTrackerTimerAccessor accessor) {
            long syncNanos = Util.getNanos();
            long syncMillis = Util.getMillis();
            if (schedule.phaseAction == TickLockstepController.TimerPhaseAction.RESET_TO_ZERO) {
                accessor.solosync$alignPhase(schedule.targetPartialTick, syncNanos, syncMillis);
            } else if (schedule.phaseAction == TickLockstepController.TimerPhaseAction.HOLD_AT_END) {
                accessor.solosync$holdPhaseAtEnd(schedule.targetPartialTick, syncNanos, syncMillis);
            }
        }
        return schedule.tickCount;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void solosync$beforeClientTick(CallbackInfo ci) {
        this.solosync$ranClientTickThisFrame = true;
        if (!SoloSyncClientRuntime.isLocalSingleplayer()) {
            return;
        }
        // 服务端刚产出本刻数据包后立刻在客户端刻开头排空本地队列，保证位置、受击、音效与击退同刻同步
        SoloSyncClientRuntime.flushLocalLoopbackPackets();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void solosync$afterClientTick(CallbackInfo ci) {
        if (SoloSyncClientRuntime.isLocalSingleplayer()) {
            TickLockstepController controller = TickLockstepController.getInstance();
            if (controller.isUltraLowLatencyActive()) {
                SoloSyncClientRuntime.fenceClientToServerChannel();
                if (controller.signalClientInputAndAwaitServer(Util.getNanos(), true)) {
                    SoloSyncClientRuntime.flushLocalLoopbackPackets();
                }
            } else {
                controller.afterClientTick();
            }
        }
    }

    @Inject(
            method = "runTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Minecraft;renderFrame(Z)V",
                    shift = At.Shift.BEFORE
            )
    )
    private void solosync$prepareDeltaTrackerBeforeRenderFrame(boolean advanceGameTime, CallbackInfo ci) {
        // 修复 MC-311292 与 MC-311328：原版将 updateFrozenState 放在 renderFrame 之后，导致 /tick step 首帧跳变且次帧回弹
        if (SoloSyncConfig.get().fix263TickStepInterpolation) {
            this.deltaTracker.updateFrozenState(!this.solosync$isLevelRunningNormally());
        }
        if (!advanceGameTime || !this.solosync$ranClientTickThisFrame) {
            return;
        }
        this.solosync$ranClientTickThisFrame = false;
        if (!SoloSyncConfig.get().recomputePartialTickAfterClientTick) {
            return;
        }
        if (this.deltaTracker instanceof DeltaTrackerTimerAccessor accessor) {
            accessor.solosync$recomputeAfterClientTicks(Util.getNanos(), Util.getMillis());
        }
    }

    @Inject(
            method = "runTick",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/Minecraft;pause:Z",
                    opcode = Opcodes.PUTFIELD,
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$syncClientPauseImmediately(boolean advanceGameTime, CallbackInfo ci) {
        if (SoloSyncClientRuntime.isLocalSingleplayer()) {
            TickLockstepController.getInstance().setPaused(this.pause, Util.getNanos());
        }
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
    private void solosync$onDisconnect(Screen screen, boolean keepResourcePacks, boolean stopSound, CallbackInfo ci) {
        SoloSyncClientRuntime.onClientLevelCleared();
    }

    @Unique
    private boolean solosync$isLevelEffectivelyFrozen() {
        return this.level != null
                && this.level.tickRateManager().isFrozen()
                && !this.level.tickRateManager().isSteppingForward();
    }
}
