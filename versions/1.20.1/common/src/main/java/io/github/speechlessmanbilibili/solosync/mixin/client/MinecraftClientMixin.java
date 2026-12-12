/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.TimerAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Timer;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import org.jetbrains.annotations.Nullable;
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
 * 1.20.1 客户端主循环调度与暂停局部刻跳变修复（MC-142160 与 MC-266656）Mixin。
 * 负责全零阻塞动态前导离散输入派发、纳秒锁相客户端刻协同、刻前排包与刻后局部刻重算。
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {

    @Shadow
    @Final
    private Timer timer;

    @Shadow
    @Final
    public GameRenderer gameRenderer;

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
    @Nullable
    public Screen screen;

    @Shadow
    @Nullable
    private Overlay overlay;

    @Shadow
    private volatile boolean pause;

    @Shadow
    private float pausePartialTick;

    @Shadow
    private int rightClickDelay;

    @Shadow
    protected int missTime;

    @Invoker("handleKeybinds")
    protected abstract void solosync$invokeHandleKeybinds();

    @Unique
    private boolean solosync$ranClientTickThisFrame = false;

    @Unique
    private boolean solosync$earlyInputPending = false;

    @Unique
    private boolean solosync$earlyInputConsumedThisTick = false;

    @Unique
    private long solosync$lastFrameStartNanos = 0L;

    @Unique
    private long solosync$lastFramePeriodNanos = 4_166_667L;

    @Inject(method = "runTick", at = @At("HEAD"))
    private void solosync$markFrameStart(boolean renderLevel, CallbackInfo ci) {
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
                    target = "Lnet/minecraft/client/Timer;advanceTime(J)I"
            )
    )
    private int solosync$coordinateClientTickBudget(Timer timerInstance, long nowMillis) {
        this.solosync$ranClientTickThisFrame = false;
        int vanillaTicks = timerInstance.advanceTime(nowMillis);
        if (!SoloSyncClientRuntime.isLocalSingleplayer()) {
            this.solosync$earlyInputPending = false;
            return vanillaTicks;
        }
        TickLockstepController.ClientTickSchedule schedule = TickLockstepController.getInstance().coordinateClientTick(
                vanillaTicks, this.pause, false, Util.getNanos()
        );
        if (timerInstance instanceof TimerAccessor accessor) {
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
        // 服务端刚产出本刻数据包后立刻在客户端刻开头排空本地入站任务队列，保证位置、受击、音效与击退同刻同步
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
                    target = "Lnet/minecraft/client/renderer/GameRenderer;render(FJZ)V",
                    shift = At.Shift.BEFORE
            )
    )
    private void solosync$recomputePartialTickBeforeRender(boolean renderLevel, CallbackInfo ci) {
        if (!renderLevel || this.pause || !this.solosync$ranClientTickThisFrame) {
            return;
        }
        this.solosync$ranClientTickThisFrame = false;
        if (!SoloSyncConfig.get().recomputePartialTickAfterClientTick) {
            return;
        }
        if (this.timer instanceof TimerAccessor accessor) {
            accessor.solosync$recomputeAfterClientTicks(Util.getNanos(), Util.getMillis());
        }
    }

    /**
     * 在 1.20.1 渲染完成并进入窗口交换与限帧前记录帧耗时，并在动态前导窗口内零阻塞派发离散输入并异步唤醒服务端。
     */
    @Inject(
            method = "runTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/platform/Window;updateDisplay()V",
                    shift = At.Shift.BEFORE
            )
    )
    private void solosync$dispatchZeroWaitLeadInputBeforeUpdateDisplay(boolean renderLevel, CallbackInfo ci) {
        long nowNanos = Util.getNanos();
        TickLockstepController controller = TickLockstepController.getInstance();
        long renderCpuNanos = this.solosync$lastFrameStartNanos != 0L
                ? Math.max(0L, nowNanos - this.solosync$lastFrameStartNanos)
                : 1_500_000L;
        controller.recordClientFrameTiming(renderCpuNanos, this.solosync$lastFramePeriodNanos);

        if (!renderLevel || this.solosync$earlyInputPending || !SoloSyncClientRuntime.isLocalSingleplayer()) {
            return;
        }
        long expectedNextFrameStartNanos = Math.max(
                nowNanos, this.solosync$lastFrameStartNanos + this.solosync$lastFramePeriodNanos
        );
        if (!controller.shouldDispatchEarlyInput(nowNanos, expectedNextFrameStartNanos, this.pause, false)) {
            return;
        }
        if (!this.pause && this.level != null && this.player != null && this.gameMode != null
                && this.overlay == null && this.screen == null
                && !this.player.isDeadOrDying() && !this.player.isSleeping()) {
            if (this.rightClickDelay > 0) {
                this.rightClickDelay--;
            }
            this.gameRenderer.pick(1.0F);
            this.gameMode.tick();
            if (this.level == null || this.player == null || this.gameMode == null) {
                return;
            }
            if (!this.pause && this.overlay == null && this.screen == null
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

    /**
     * 修复 MC-142160 与 MC-266656（解除暂停分支）：
     * 原版误用旧 pause 状态做分支判断，导致取消暂停时误写 pausePartialTick；此处改为将 pausePartialTick 恢复回 timer.partialTick。
     */
    @Redirect(
            method = "runTick",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/Minecraft;pausePartialTick:F",
                    opcode = Opcodes.PUTFIELD
            )
    )
    private void solosync$fixUnpauseRestorePartialTick(Minecraft instance, float value) {
        if (SoloSyncConfig.get().fixPausePartialTickJump) {
            if (this.timer instanceof TimerAccessor accessor) {
                accessor.solosync$alignPhase(this.pausePartialTick, Util.getNanos(), Util.getMillis());
            } else {
                this.timer.partialTick = this.pausePartialTick;
            }
            return;
        }
        this.pausePartialTick = value;
    }

    /**
     * 修复 MC-142160 与 MC-266656（进入暂停分支）：
     * 原版在进入暂停时误用旧 pausePartialTick 覆盖 timer.partialTick；此处改为把当前 timer.partialTick 快照保存到 pausePartialTick。
     */
    @Redirect(
            method = "runTick",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/Timer;partialTick:F",
                    opcode = Opcodes.PUTFIELD
            )
    )
    private void solosync$fixPauseSavePartialTick(Timer timerInstance, float value) {
        if (SoloSyncConfig.get().fixPausePartialTickJump) {
            this.pausePartialTick = timerInstance.partialTick;
            return;
        }
        timerInstance.partialTick = value;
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
        if (this.pause) {
            this.solosync$earlyInputPending = false;
            this.solosync$earlyInputConsumedThisTick = false;
        }
        if (SoloSyncClientRuntime.isLocalSingleplayer()) {
            TickLockstepController.getInstance().setPaused(this.pause, Util.getNanos());
        }
    }

    @Inject(method = "clearLevel(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("HEAD"))
    private void solosync$onClearLevel(Screen nextScreen, CallbackInfo ci) {
        this.solosync$earlyInputPending = false;
        this.solosync$earlyInputConsumedThisTick = false;
        SoloSyncClientRuntime.onClientLevelCleared();
    }
}
