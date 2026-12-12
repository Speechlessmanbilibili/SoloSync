/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.DeltaTrackerTimerAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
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
 * 26.4 客户端主循环调度 Mixin。
 * 负责全零阻塞动态前导离散输入派发、纳秒锁相客户端刻协同、刻前排包、
 * renderFrame 前冻结态提前刷新（MC-311292 与 MC-311328）及刻后局部刻重算。
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {

    @Shadow
    @Final
    private DeltaTracker.Timer deltaTracker;

    @Shadow
    @Final
    public Gui gui;

    @Shadow
    @Nullable
    public ClientLevel level;

    @Shadow
    @Nullable
    public LocalPlayer player;

    @Shadow
    @Nullable
    public MultiPlayerGameMode gameMode;

    @Shadow
    private volatile boolean pause;

    @Shadow
    private int rightClickDelay;

    @Shadow
    protected int missTime;

    @Invoker("isLevelRunningNormally")
    protected abstract boolean solosync$isLevelRunningNormally();

    @Invoker("pick")
    protected abstract void solosync$invokePick(float partialTicks);

    @Invoker("handleKeybinds")
    protected abstract void solosync$invokeHandleKeybinds();

    @Unique
    private boolean solosync$ranClientTickThisFrame = false;

    /** 本逻辑刻周期是否已在渲染帧尾提前派发过离散输入，待刻边界 tick() 时跳过重复调用 */
    @Unique
    private boolean solosync$earlyInputPending = false;

    /** 当前正在执行的 tick() 是否消费了前导离散输入标记 */
    @Unique
    private boolean solosync$earlyInputConsumedThisTick = false;

    @Unique
    private long solosync$lastFrameStartNanos = 0L;

    @Unique
    private long solosync$lastFramePeriodNanos = 4_166_667L;

    @Inject(method = "runTick", at = @At("HEAD"))
    private void solosync$markFrameStart(boolean advanceGameTime, CallbackInfo ci) {
        long nowNanos = Util.getNanos();
        if (this.solosync$lastFrameStartNanos != 0L) {
            long period = nowNanos - this.solosync$lastFrameStartNanos;
            if (period > 0L) {
                this.solosync$lastFramePeriodNanos = period;
            }
        }
        this.solosync$lastFrameStartNanos = nowNanos;
    }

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
            this.solosync$earlyInputPending = false;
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
        this.solosync$earlyInputConsumedThisTick = this.solosync$earlyInputPending;
        this.solosync$earlyInputPending = false;
        if (!SoloSyncClientRuntime.isLocalSingleplayer()) {
            this.solosync$earlyInputConsumedThisTick = false;
            return;
        }
        // 服务端已提前产出或刚产出本刻数据包，在客户端刻开头立刻排空本地队列，保证位姿、受击、音效与击退同刻同步
        SoloSyncClientRuntime.flushLocalLoopbackPackets();
    }

    @Redirect(
            method = "tick",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/Minecraft;rightClickDelay:I",
                    opcode = Opcodes.PUTFIELD
            )
    )
    private void solosync$skipDuplicateRightClickDecay(Minecraft instance, int newValue) {
        if (this.solosync$earlyInputConsumedThisTick && newValue < this.rightClickDelay) {
            return;
        }
        this.rightClickDelay = newValue;
    }

    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;tick()V"
            )
    )
    private void solosync$skipDuplicateGameModeTick(MultiPlayerGameMode mode) {
        if (this.solosync$earlyInputConsumedThisTick) {
            return;
        }
        mode.tick();
    }

    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Minecraft;handleKeybinds()V"
            )
    )
    private void solosync$skipDuplicateHandleKeybinds(Minecraft instance) {
        if (this.solosync$earlyInputConsumedThisTick) {
            return;
        }
        this.solosync$invokeHandleKeybinds();
    }

    @Redirect(
            method = "tick",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/Minecraft;missTime:I",
                    opcode = Opcodes.PUTFIELD
            )
    )
    private void solosync$skipDuplicateMissTimeDecay(Minecraft instance, int newValue) {
        if (this.solosync$earlyInputConsumedThisTick && newValue < this.missTime) {
            return;
        }
        this.missTime = newValue;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void solosync$afterClientTick(CallbackInfo ci) {
        this.solosync$earlyInputConsumedThisTick = false;
        if (SoloSyncClientRuntime.isLocalSingleplayer()) {
            TickLockstepController.getInstance().afterClientTick(Util.getNanos());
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

    /**
     * 在 26.4 GPU 渲染命令提交之后（无条件执行，不受窗口最小化或 Surface 重建影响）、
     * 窗口呈现与限帧睡眠之前记录真实帧耗时，并在进入动态前导窗口时零阻塞派发离散输入并异步唤醒内置服务端，
     * 全程不触碰 LocalPlayer 位移与单时钟 partialTick。
     */
    @Inject(
            method = "renderFrame",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;submit()V",
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$dispatchZeroWaitLeadInputAfterSubmit(boolean advanceGameTime, CallbackInfo ci) {
        long nowNanos = Util.getNanos();
        TickLockstepController controller = TickLockstepController.getInstance();
        long renderCpuNanos = this.solosync$lastFrameStartNanos != 0L
                ? Math.max(0L, nowNanos - this.solosync$lastFrameStartNanos)
                : 1_500_000L;
        controller.recordClientFrameTiming(renderCpuNanos, this.solosync$lastFramePeriodNanos);

        if (!advanceGameTime || this.solosync$earlyInputPending || !SoloSyncClientRuntime.isLocalSingleplayer()) {
            return;
        }
        boolean frozen = this.solosync$isLevelEffectivelyFrozen();
        long expectedNextFrameStartNanos = Math.max(
                nowNanos, this.solosync$lastFrameStartNanos + this.solosync$lastFramePeriodNanos
        );
        if (!controller.shouldDispatchEarlyInput(nowNanos, expectedNextFrameStartNanos, this.pause, frozen)) {
            return;
        }
        // 仅在纯游戏视角（无界面、无覆盖层、未暂停且玩家存活未睡眠）提前执行离散按键派发；打开背包或箱子时仍唤醒服务端以保 GUI 低延迟
        if (!this.pause && this.level != null && this.player != null && this.gameMode != null
                && this.gui.overlay() == null && this.gui.screen() == null
                && !this.player.isDeadOrDying() && !this.player.isSleeping()) {
            if (this.rightClickDelay > 0) {
                this.rightClickDelay--;
            }
            this.solosync$invokePick(1.0F);
            this.gameMode.tick();
            // gameMode.tick() 内部可能触发断连清空 level/player 或切屏，此处二次校验后再派发按键以彻底杜绝 NPE
            if (this.level == null || this.player == null || this.gameMode == null) {
                return;
            }
            if (!this.pause && this.gui.overlay() == null && this.gui.screen() == null
                    && !this.player.isDeadOrDying() && !this.player.isSleeping()) {
                this.solosync$invokeHandleKeybinds();
                if (this.missTime > 0) {
                    this.missTime--;
                }
            }
            this.solosync$earlyInputPending = true;
        }
        SoloSyncClientRuntime.fenceClientToServerChannel();
        controller.onEarlyInputDispatchedAndWakeServer(Util.getNanos());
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
        if (this.pause) {
            this.solosync$earlyInputPending = false;
            this.solosync$earlyInputConsumedThisTick = false;
        }
        if (SoloSyncClientRuntime.isLocalSingleplayer()) {
            TickLockstepController.getInstance().setPaused(this.pause, Util.getNanos());
        }
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
    private void solosync$onDisconnect(Screen screen, boolean keepResourcePacks, boolean stopSound, CallbackInfo ci) {
        this.solosync$earlyInputPending = false;
        this.solosync$earlyInputConsumedThisTick = false;
        SoloSyncClientRuntime.onClientLevelCleared();
    }

    @Unique
    private boolean solosync$isLevelEffectivelyFrozen() {
        return this.level != null
                && this.level.tickRateManager().isFrozen()
                && !this.level.tickRateManager().isSteppingForward();
    }
}
