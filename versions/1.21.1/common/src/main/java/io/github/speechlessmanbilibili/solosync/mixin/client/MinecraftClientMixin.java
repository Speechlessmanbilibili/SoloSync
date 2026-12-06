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
 * 负责交替锁步的客户端回合同步、本地数据包即时排空、刻后局部刻重算以及切换世界清理。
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
        TickLockstepController.ClientTickSchedule schedule = TickLockstepController.getInstance().coordinateClientTick(
                vanillaTicks, this.pause, this.solosync$isLevelEffectivelyFrozen(), Util.getNanos()
        );
        if (timerInstance instanceof DeltaTrackerTimerAccessor accessor) {
            if (schedule.phaseAction == TickLockstepController.TimerPhaseAction.RESET_TO_ZERO) {
                accessor.solosync$resetPhaseToZero(Util.getMillis());
            } else if (schedule.phaseAction == TickLockstepController.TimerPhaseAction.HOLD_AT_END) {
                accessor.solosync$holdPhaseAtEnd(Util.getMillis());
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
            TickLockstepController.getInstance().afterClientTick();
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
            accessor.solosync$recomputeAfterClientTicks(Util.getMillis());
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
