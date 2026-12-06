package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.Util;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerTickRateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BooleanSupplier;

/**
 * 单人内置服务端交替锁步接入 Mixin。
 * 监控内置服务端生命周期、暂停状态与动态刻速管理器（适配 /tick rate 与 /tick freeze）。
 */
@Mixin(IntegratedServer.class)
public abstract class IntegratedServerMixin {

    @Shadow
    private boolean paused;

    @Inject(method = "initServer", at = @At("RETURN"))
    private void solosync$onIntegratedServerInit(CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue())) {
            TickLockstepController.getInstance().beginSingleplayerSession(Util.getNanos());
        }
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void solosync$onIntegratedServerStop(CallbackInfo ci) {
        TickLockstepController.getInstance().endSingleplayerSession();
    }

    @Inject(method = "halt", at = @At("HEAD"))
    private void solosync$onIntegratedServerHalt(boolean waitForServer, CallbackInfo ci) {
        TickLockstepController.getInstance().endSingleplayerSession();
    }

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void solosync$syncPauseState(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        TickLockstepController.getInstance().setPaused(this.paused, Util.getNanos());
    }

    @Inject(
            method = "tickServer",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/MinecraftServer;tickServer(Ljava/util/function/BooleanSupplier;)V",
                    shift = At.Shift.BEFORE
            )
    )
    private void solosync$beforeSuperTickServer(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        ServerTickRateManager rateManager = server.tickRateManager();
        long targetTickNanos = rateManager.nanosecondsPerTick();
        boolean frozen = rateManager.isFrozen() && !rateManager.isSteppingForward();
        TickLockstepController.getInstance().beforeServerTick(Util.getNanos(), targetTickNanos, frozen, true);
    }

    @Inject(
            method = "tickServer",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/MinecraftServer;tickServer(Ljava/util/function/BooleanSupplier;)V",
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$afterSuperTickServer(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        ServerTickRateManager rateManager = server.tickRateManager();
        long targetTickNanos = rateManager.nanosecondsPerTick();
        boolean frozen = rateManager.isFrozen() && !rateManager.isSteppingForward();
        TickLockstepController.getInstance().afterServerTick(Util.getNanos(), targetTickNanos, frozen);
    }
}
