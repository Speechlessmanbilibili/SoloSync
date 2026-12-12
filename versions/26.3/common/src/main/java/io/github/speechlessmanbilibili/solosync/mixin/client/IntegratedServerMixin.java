/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.MinecraftServerClockAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.util.Util;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BooleanSupplier;

/**
 * 26.3 单人内置服务端交替锁步接入 Mixin。
 * 精准在 paused 字段写入后同步暂停态、在等待客户端后补偿 nextTickTimeNanos，并在唤醒客户端前执行本地 Netty 通道栅栏。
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

    @Inject(
            method = "tickServer",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/server/IntegratedServer;paused:Z",
                    opcode = Opcodes.PUTFIELD,
                    shift = At.Shift.AFTER
            )
    )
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
        MinecraftServer server = (MinecraftServer) (Object) this;
        ServerTickRateManager rateManager = server.tickRateManager();
        long targetTickNanos = rateManager.nanosecondsPerTick();
        boolean bypassed = (rateManager.isFrozen() && !rateManager.isSteppingForward()) || rateManager.isSprinting();
        long waitedNanos = TickLockstepController.getInstance().beforeServerTick(Util.getNanos(), targetTickNanos, bypassed, true);
        if (waitedNanos > 0L && server instanceof MinecraftServerClockAccessor clockAccessor) {
            clockAccessor.solosync$compensateTickDeadlineNanos(waitedNanos);
        }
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
        SoloSyncClientRuntime.fenceLocalNettyChannels(server);
        ServerTickRateManager rateManager = server.tickRateManager();
        long targetTickNanos = rateManager.nanosecondsPerTick();
        boolean bypassed = (rateManager.isFrozen() && !rateManager.isSteppingForward()) || rateManager.isSprinting();
        TickLockstepController.getInstance().afterServerTick(Util.getNanos(), targetTickNanos, bypassed);
    }
}
