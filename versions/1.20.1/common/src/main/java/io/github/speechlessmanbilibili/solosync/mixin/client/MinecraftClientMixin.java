package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.TimerAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Timer;
import net.minecraft.client.gui.screens.Screen;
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
 * 1.20.1 客户端主循环调度与暂停局部刻跳变修复（MC-142160 与 MC-266656）Mixin。
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {

    @Shadow
    @Final
    private Timer timer;

    @Shadow
    private volatile boolean pause;

    @Shadow
    private float pausePartialTick;

    @Unique
    private boolean solosync$ranClientTickThisFrame = false;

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
        if (!SoloSyncClientRuntime.isLocalSingleplayer()) {
            return;
        }
        // 服务端刚产出本刻数据包后立刻在客户端刻开头排空本地入站任务队列，保证位置、受击、音效与击退同刻同步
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
        if (SoloSyncClientRuntime.isLocalSingleplayer()) {
            TickLockstepController.getInstance().setPaused(this.pause, Util.getNanos());
        }
    }

    @Inject(method = "clearLevel(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("HEAD"))
    private void solosync$onClearLevel(Screen nextScreen, CallbackInfo ci) {
        SoloSyncClientRuntime.onClientLevelCleared();
    }
}
