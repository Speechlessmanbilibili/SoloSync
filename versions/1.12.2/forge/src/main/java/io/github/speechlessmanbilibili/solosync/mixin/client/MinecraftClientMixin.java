package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.TimerAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.util.Timer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 客户端主循环调度 Mixin。
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {

    @Shadow
    @Final
    private Timer timer;

    @Shadow
    private boolean isGamePaused;

    @Unique
    private boolean solosync$ranClientTickThisFrame = false;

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
            if (schedule.phaseAction == TickLockstepController.TimerPhaseAction.RESET_TO_ZERO) {
                accessor.solosync$resetPhaseToZero(Minecraft.getSystemTime());
            } else if (schedule.phaseAction == TickLockstepController.TimerPhaseAction.HOLD_AT_END) {
                accessor.solosync$holdPhaseAtEnd(Minecraft.getSystemTime());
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
            TickLockstepController.getInstance().afterClientTick();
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
                ((TimerAccessor) this.timer).solosync$recomputeAfterClientTicks(Minecraft.getSystemTime());
                effectivePartialTicks = this.timer.renderPartialTicks;
            }
        }
        renderer.updateCameraAndRender(effectivePartialTicks, nanoTime);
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
