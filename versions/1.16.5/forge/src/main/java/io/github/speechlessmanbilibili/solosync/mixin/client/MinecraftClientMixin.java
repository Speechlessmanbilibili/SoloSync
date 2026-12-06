package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.TimerAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.Timer;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Forge 客户端主循环调度 Mixin。
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {

    @Shadow
    @Final
    private Timer timer;

    @Shadow
    private volatile boolean pause;

    @Unique
    private boolean solosync$ranClientTickThisFrame = false;

    @Redirect(
            method = "runTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/util/Timer;advanceTime(J)I"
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
        if (timerInstance instanceof TimerAccessor) {
            TimerAccessor accessor = (TimerAccessor) timerInstance;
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
        if (this.timer instanceof TimerAccessor) {
            ((TimerAccessor) this.timer).solosync$recomputeAfterClientTicks(Util.getMillis());
        }
    }

    @Inject(method = "clearLevel(Lnet/minecraft/client/gui/screen/Screen;)V", at = @At("HEAD"))
    private void solosync$onClearLevel(Screen nextScreen, CallbackInfo ci) {
        SoloSyncClientRuntime.onClientLevelCleared();
    }
}
