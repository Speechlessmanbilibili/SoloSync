package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.DeltaTrackerTimerAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.21.1 客户端主循环调度 Mixin。
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {

    @Shadow
    @Final
    private DeltaTracker.Timer timer;

    @Shadow
    @Nullable
    public ClientLevel level;

    @Shadow
    private volatile boolean pause;

    @Unique
    private boolean solosync$ranClientTickThisFrame = false;

    @Redirect(
            method = "runTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/DeltaTracker$Timer;advanceTime(JZ)I"
            )
    )
    private int solosync$coordinateClientTickBudget(DeltaTracker.Timer timerInstance, long nowMillis, boolean renderLevel) {
        this.solosync$ranClientTickThisFrame = false;
        int vanillaTicks = timerInstance.advanceTime(nowMillis, renderLevel);
        if (!renderLevel || !SoloSyncClientRuntime.isLocalSingleplayer()) {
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
                    target = "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V",
                    shift = At.Shift.BEFORE
            )
    )
    private void solosync$recomputePartialTickBeforeRender(boolean renderLevel, CallbackInfo ci) {
        if (!renderLevel || !this.solosync$ranClientTickThisFrame) {
            return;
        }
        this.solosync$ranClientTickThisFrame = false;
        if (!SoloSyncConfig.get().recomputePartialTickAfterClientTick) {
            return;
        }
        if (this.timer instanceof DeltaTrackerTimerAccessor accessor) {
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
    private void solosync$syncClientPauseImmediately(boolean renderLevel, CallbackInfo ci) {
        if (SoloSyncClientRuntime.isLocalSingleplayer()) {
            TickLockstepController.getInstance().setPaused(this.pause, Util.getNanos());
        }
    }

    @Inject(method = "clearClientLevel", at = @At("HEAD"))
    private void solosync$onClearClientLevel(Screen nextScreen, CallbackInfo ci) {
        SoloSyncClientRuntime.onClientLevelCleared();
    }

    @Unique
    private boolean solosync$isLevelEffectivelyFrozen() {
        return this.level != null
                && this.level.tickRateManager().isFrozen()
                && !this.level.tickRateManager().isSteppingForward();
    }
}
