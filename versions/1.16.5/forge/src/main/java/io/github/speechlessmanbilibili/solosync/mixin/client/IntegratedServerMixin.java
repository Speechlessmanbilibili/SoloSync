package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BooleanSupplier;

/**
 * 1.16.5 Forge 单人内置服务端交替锁步接入 Mixin。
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
        long now = Util.getNanos();
        IntegratedServer self = (IntegratedServer) (Object) this;
        TickLockstepController controller = TickLockstepController.getInstance();
        controller.setLanPublished(self.isPublished(), now);
        controller.setPaused(this.paused, now);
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
        TickLockstepController.getInstance().beforeServerTick(
                Util.getNanos(), SoloSyncConstants.DEFAULT_NANOS_PER_TICK, false, true
        );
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
        TickLockstepController.getInstance().afterServerTick(
                Util.getNanos(), SoloSyncConstants.DEFAULT_NANOS_PER_TICK, false
        );
    }
}
