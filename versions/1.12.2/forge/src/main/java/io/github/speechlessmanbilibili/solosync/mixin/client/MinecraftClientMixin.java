/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.MinecraftScheduledTasksAccessor;
import io.github.speechlessmanbilibili.solosync.access.TimerAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.util.Timer;
import net.minecraft.util.Util;
import org.apache.logging.log4j.Logger;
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

import java.io.IOException;
import java.util.Queue;
import java.util.concurrent.FutureTask;

/**
 * 1.12.2 客户端主循环调度、入站任务队列排空与暂停局部刻跳变修复（MC-142160）Mixin。
 * 负责全零阻塞动态前导离散输入派发、纳秒锁相客户端刻协同、刻前排包与刻后局部刻重算。
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin implements MinecraftScheduledTasksAccessor {

    @Shadow
    @Final
    private static Logger LOGGER;

    @Shadow
    @Final
    private Timer timer;

    @Shadow
    public EntityRenderer entityRenderer;

    @Shadow
    public WorldClient world;

    @Shadow
    public EntityPlayerSP player;

    @Shadow
    public PlayerControllerMP playerController;

    @Shadow
    public GuiScreen currentScreen;

    @Shadow
    private boolean isGamePaused;

    @Shadow
    private float renderPartialTicksPaused;

    @Shadow
    private int rightClickDelayTimer;

    @Shadow
    private int leftClickCounter;

    @Shadow
    @Final
    private Queue<FutureTask<?>> scheduledTasks;

    @Invoker("runTickMouse")
    protected abstract void solosync$invokeRunTickMouse() throws IOException;

    @Invoker("runTickKeyboard")
    protected abstract void solosync$invokeRunTickKeyboard() throws IOException;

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

    @Override
    public void solosync$drainScheduledTasks() {
        while (true) {
            FutureTask<?> task;
            synchronized (this.scheduledTasks) {
                task = this.scheduledTasks.poll();
            }
            if (task == null) {
                break;
            }
            Util.runTask(task, LOGGER);
        }
    }

    @Inject(method = "runGameLoop", at = @At("HEAD"))
    private void solosync$markFrameStart(CallbackInfo ci) {
        long nowNanos = System.nanoTime();
        if (this.solosync$lastFrameStartNanos != 0L) {
            long period = nowNanos - this.solosync$lastFrameStartNanos;
            if (period > 0L) {
                this.solosync$lastFramePeriodNanos = period;
            }
        }
        this.solosync$lastFrameStartNanos = nowNanos;
    }

    @Inject(
            method = "runGameLoop",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/util/Timer;updateTimer()V",
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$coordinateClientTickBudget(CallbackInfo ci) {
        this.solosync$ranClientTickThisFrame = false;
        if (!SoloSyncClientRuntime.isLocalSingleplayer()) {
            this.solosync$earlyInputPending = false;
            return;
        }
        TickLockstepController.ClientTickSchedule schedule = TickLockstepController.getInstance().coordinateClientTick(
                this.timer.elapsedTicks, this.isGamePaused, false, System.nanoTime()
        );
        if (this.timer instanceof TimerAccessor) {
            TimerAccessor accessor = (TimerAccessor) this.timer;
            long syncNanos = System.nanoTime();
            long syncMillis = Minecraft.getSystemTime();
            if (schedule.phaseAction == TickLockstepController.TimerPhaseAction.RESET_TO_ZERO) {
                accessor.solosync$alignPhase(schedule.targetPartialTick, syncNanos, syncMillis);
            } else if (schedule.phaseAction == TickLockstepController.TimerPhaseAction.HOLD_AT_END) {
                accessor.solosync$holdPhaseAtEnd(schedule.targetPartialTick, syncNanos, syncMillis);
            }
        }
        this.timer.elapsedTicks = schedule.tickCount;
    }

    @Inject(method = "runTick", at = @At("HEAD"))
    private void solosync$beforeClientTick(CallbackInfo ci) {
        this.solosync$ranClientTickThisFrame = true;
        this.solosync$earlyInputConsumedThisTick = this.solosync$earlyInputPending;
        this.solosync$earlyInputPending = false;
        if (!SoloSyncClientRuntime.isLocalSingleplayer()) {
            this.solosync$earlyInputConsumedThisTick = false;
            return;
        }
        SoloSyncClientRuntime.flushLocalLoopbackPackets();
    }

    @Redirect(
            method = "runTick",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/Minecraft;rightClickDelayTimer:I",
                    opcode = Opcodes.PUTFIELD
            )
    )
    private void solosync$skipDuplicateRightClickDecay(Minecraft instance, int newValue) {
        if (this.solosync$earlyInputConsumedThisTick && newValue < this.rightClickDelayTimer) {
            return;
        }
        this.rightClickDelayTimer = newValue;
    }

    @Redirect(
            method = "runTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/multiplayer/PlayerControllerMP;updateController()V"
            )
    )
    private void solosync$skipDuplicateControllerUpdate(PlayerControllerMP controller) {
        if (this.solosync$earlyInputConsumedThisTick) {
            return;
        }
        controller.updateController();
    }

    @Redirect(
            method = "runTick",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/Minecraft;leftClickCounter:I",
                    opcode = Opcodes.PUTFIELD
            )
    )
    private void solosync$skipDuplicateLeftClickCounterDecay(Minecraft instance, int newValue) {
        if (this.solosync$earlyInputConsumedThisTick && newValue < this.leftClickCounter) {
            return;
        }
        this.leftClickCounter = newValue;
    }

    @Redirect(
            method = "runTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Minecraft;runTickMouse()V"
            )
    )
    private void solosync$skipDuplicateRunTickMouse(Minecraft instance) throws IOException {
        if (this.solosync$earlyInputConsumedThisTick) {
            return;
        }
        this.solosync$invokeRunTickMouse();
    }

    @Redirect(
            method = "runTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Minecraft;runTickKeyboard()V"
            )
    )
    private void solosync$skipDuplicateRunTickKeyboard(Minecraft instance) throws IOException {
        if (this.solosync$earlyInputConsumedThisTick) {
            return;
        }
        this.solosync$invokeRunTickKeyboard();
    }

    @Inject(method = "runTick", at = @At("TAIL"))
    private void solosync$afterClientTick(CallbackInfo ci) {
        this.solosync$earlyInputConsumedThisTick = false;
        if (SoloSyncClientRuntime.isLocalSingleplayer()) {
            TickLockstepController.getInstance().afterClientTick(System.nanoTime());
        }
    }

    @Redirect(
            method = "runGameLoop",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/EntityRenderer;updateCameraAndRender(FJ)V"
            )
    )
    private void solosync$recomputePartialTickAndRender(EntityRenderer renderer, float partialTicks, long nanoTime) {
        float effectivePartialTicks = partialTicks;
        if (!this.isGamePaused && this.solosync$ranClientTickThisFrame) {
            this.solosync$ranClientTickThisFrame = false;
            if (SoloSyncConfig.get().recomputePartialTickAfterClientTick && this.timer instanceof TimerAccessor) {
                ((TimerAccessor) this.timer).solosync$recomputeAfterClientTicks(System.nanoTime(), Minecraft.getSystemTime());
                effectivePartialTicks = this.timer.renderPartialTicks;
            }
        }
        renderer.updateCameraAndRender(effectivePartialTicks, nanoTime);
    }

    /**
     * 在 1.12.2 画面交换（含垂直同步）与 Display.sync 限帧之前记录帧耗时，并在动态前导窗口内零阻塞派发离散输入并异步唤醒服务端。
     */
    @Inject(
            method = "runGameLoop",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Minecraft;updateDisplay()V",
                    shift = At.Shift.BEFORE
            )
    )
    private void solosync$dispatchZeroWaitLeadInputBeforeUpdateDisplay(CallbackInfo ci) {
        long nowNanos = System.nanoTime();
        TickLockstepController controller = TickLockstepController.getInstance();
        long renderCpuNanos = this.solosync$lastFrameStartNanos != 0L
                ? Math.max(0L, nowNanos - this.solosync$lastFrameStartNanos)
                : 1_500_000L;
        controller.recordClientFrameTiming(renderCpuNanos, this.solosync$lastFramePeriodNanos);

        if (this.solosync$earlyInputPending || !SoloSyncClientRuntime.isLocalSingleplayer()) {
            return;
        }
        long expectedNextFrameStartNanos = Math.max(
                nowNanos, this.solosync$lastFrameStartNanos + this.solosync$lastFramePeriodNanos
        );
        if (!controller.shouldDispatchEarlyInput(nowNanos, expectedNextFrameStartNanos, this.isGamePaused, false)) {
            return;
        }
        if (!this.isGamePaused && this.world != null && this.player != null && this.playerController != null
                && this.currentScreen == null
                && this.player.getHealth() > 0.0F && !this.player.isPlayerSleeping()) {
            if (this.rightClickDelayTimer > 0) {
                this.rightClickDelayTimer--;
            }
            if (this.entityRenderer != null) {
                this.entityRenderer.getMouseOver(1.0F);
            }
            this.playerController.updateController();
            if (this.world == null || this.player == null || this.playerController == null) {
                return;
            }
            boolean completedInput = true;
            if (!this.isGamePaused && this.currentScreen == null
                    && this.player.getHealth() > 0.0F && !this.player.isPlayerSleeping()) {
                try {
                    // 1.12.2 使用 LWJGL 2 轮询，须先执行 runTickMouse 与 runTickKeyboard 才能拉取最新键鼠事件并触发 processKeyBinds
                    this.solosync$invokeRunTickMouse();
                    if (this.world == null || this.player == null || this.playerController == null) {
                        return;
                    }
                    if (!this.isGamePaused && this.currentScreen == null
                            && this.player.getHealth() > 0.0F && !this.player.isPlayerSleeping()) {
                        if (this.leftClickCounter > 0) {
                            this.leftClickCounter--;
                        }
                        this.solosync$invokeRunTickKeyboard();
                    }
                } catch (IOException ignored) {
                    // 异常时保留原版 runTick() 正常轮询，避免吞掉当刻输入
                    completedInput = false;
                }
            }
            if (completedInput) {
                this.solosync$earlyInputPending = true;
            }
        }
        SoloSyncClientRuntime.fenceClientToServerChannel();
        controller.onEarlyInputDispatchedAndWakeServer(System.nanoTime());
    }

    /**
     * 修复 MC-142160（解除暂停分支）：将暂停快照 renderPartialTicksPaused 恢复回 timer.renderPartialTicks。
     */
    @Redirect(
            method = "runGameLoop",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/Minecraft;renderPartialTicksPaused:F",
                    opcode = Opcodes.PUTFIELD
            )
    )
    private void solosync$fixUnpauseRestorePartialTick(Minecraft instance, float value) {
        if (SoloSyncConfig.get().fixPausePartialTickJump) {
            if (this.timer instanceof TimerAccessor) {
                ((TimerAccessor) this.timer).solosync$alignPhase(
                        this.renderPartialTicksPaused, System.nanoTime(), Minecraft.getSystemTime()
                );
            } else {
                this.timer.renderPartialTicks = this.renderPartialTicksPaused;
            }
            return;
        }
        this.renderPartialTicksPaused = value;
    }

    /**
     * 修复 MC-142160（进入暂停分支）：保存当前 timer.renderPartialTicks 至 renderPartialTicksPaused。
     */
    @Redirect(
            method = "runGameLoop",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/util/Timer;renderPartialTicks:F",
                    opcode = Opcodes.PUTFIELD
            )
    )
    private void solosync$fixPauseSavePartialTick(Timer timerInstance, float value) {
        if (SoloSyncConfig.get().fixPausePartialTickJump) {
            this.renderPartialTicksPaused = timerInstance.renderPartialTicks;
            return;
        }
        timerInstance.renderPartialTicks = value;
    }

    @Inject(
            method = "runGameLoop",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/Minecraft;isGamePaused:Z",
                    opcode = Opcodes.PUTFIELD,
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$syncClientPauseImmediately(CallbackInfo ci) {
        if (this.isGamePaused) {
            this.solosync$earlyInputPending = false;
            this.solosync$earlyInputConsumedThisTick = false;
        }
        if (SoloSyncClientRuntime.isLocalSingleplayer()) {
            TickLockstepController.getInstance().setPaused(this.isGamePaused, System.nanoTime());
        }
    }

    @Inject(
            method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V",
            at = @At("HEAD")
    )
    private void solosync$onLoadWorld(WorldClient worldClientIn, String loadingMessage, CallbackInfo ci) {
        this.solosync$earlyInputPending = false;
        this.solosync$earlyInputConsumedThisTick = false;
        if (worldClientIn == null) {
            SoloSyncClientRuntime.onClientWorldCleared();
        }
    }
}
