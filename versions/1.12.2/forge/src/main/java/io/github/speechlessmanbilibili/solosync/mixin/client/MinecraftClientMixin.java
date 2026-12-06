package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.MinecraftScheduledTasksAccessor;
import io.github.speechlessmanbilibili.solosync.access.TimerAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.client.Minecraft;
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
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Queue;
import java.util.concurrent.FutureTask;

/**
 * 1.12.2 客户端主循环调度、入站任务队列排空与暂停局部刻跳变修复（MC-142160）Mixin。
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
    private boolean isGamePaused;

    @Shadow
    private float renderPartialTicksPaused;

    @Shadow
    @Final
    private Queue<FutureTask<?>> scheduledTasks;

    @Unique
    private boolean solosync$ranClientTickThisFrame = false;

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
        if (!SoloSyncClientRuntime.isLocalSingleplayer()) {
            return;
        }
        SoloSyncClientRuntime.flushLocalLoopbackPackets();
    }

    @Inject(method = "runTick", at = @At("TAIL"))
    private void solosync$afterClientTick(CallbackInfo ci) {
        if (SoloSyncClientRuntime.isLocalSingleplayer()) {
            TickLockstepController controller = TickLockstepController.getInstance();
            if (controller.isUltraLowLatencyActive()) {
                SoloSyncClientRuntime.fenceClientToServerChannel();
                if (controller.signalClientInputAndAwaitServer(System.nanoTime(), true)) {
                    SoloSyncClientRuntime.flushLocalLoopbackPackets();
                }
            } else {
                controller.afterClientTick();
            }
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
        if (SoloSyncClientRuntime.isLocalSingleplayer()) {
            TickLockstepController.getInstance().setPaused(this.isGamePaused, System.nanoTime());
        }
    }

    @Inject(
            method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V",
            at = @At("HEAD")
    )
    private void solosync$onLoadWorld(WorldClient worldClientIn, String loadingMessage, CallbackInfo ci) {
        if (worldClientIn == null) {
            SoloSyncClientRuntime.onClientWorldCleared();
        }
    }
}
