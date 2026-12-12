/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.MinecraftServerClockAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConstants;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.integrated.IntegratedServer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.12.2 单人内置服务端交替锁步接入 Mixin。
 */
@Mixin(IntegratedServer.class)
public abstract class IntegratedServerMixin {

    @Shadow
    private boolean isGamePaused;

    @Inject(method = "init", at = @At("RETURN"))
    private void solosync$onIntegratedServerInit(CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue())) {
            TickLockstepController.getInstance().beginSingleplayerSession(System.nanoTime());
        }
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void solosync$onIntegratedServerStop(CallbackInfo ci) {
        TickLockstepController.getInstance().endSingleplayerSession();
    }

    @Inject(method = "initiateShutdown", at = @At("HEAD"))
    private void solosync$onIntegratedServerShutdown(CallbackInfo ci) {
        TickLockstepController.getInstance().endSingleplayerSession();
    }

    @Inject(
            method = "tick",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/server/integrated/IntegratedServer;isGamePaused:Z",
                    opcode = Opcodes.PUTFIELD,
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$syncPauseState(CallbackInfo ci) {
        long now = System.nanoTime();
        IntegratedServer self = (IntegratedServer) (Object) this;
        TickLockstepController controller = TickLockstepController.getInstance();
        controller.setLanPublished(self.getPublic(), now);
        controller.setPaused(this.isGamePaused, now);
    }

    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/MinecraftServer;tick()V",
                    shift = At.Shift.BEFORE
            )
    )
    private void solosync$beforeSuperTick(CallbackInfo ci) {
        long waitedNanos = TickLockstepController.getInstance().beforeServerTick(
                System.nanoTime(), SoloSyncConstants.DEFAULT_NANOS_PER_TICK, false, true
        );
        MinecraftServer server = (MinecraftServer) (Object) this;
        if (waitedNanos > 0L && server instanceof MinecraftServerClockAccessor) {
            ((MinecraftServerClockAccessor) server).solosync$compensateTickDeadlineNanos(waitedNanos);
        }
    }

    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/MinecraftServer;tick()V",
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$afterSuperTick(CallbackInfo ci) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        SoloSyncClientRuntime.fenceLocalNettyChannels(server);
        TickLockstepController.getInstance().afterServerTick(
                System.nanoTime(), SoloSyncConstants.DEFAULT_NANOS_PER_TICK, false
        );
    }
}
