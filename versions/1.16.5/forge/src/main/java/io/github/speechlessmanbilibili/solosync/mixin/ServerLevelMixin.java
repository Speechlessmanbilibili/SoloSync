/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.DeferredEntitySyncAccessor;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.server.ServerChunkProvider;
import net.minecraft.world.server.ServerWorld;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/**
 * 1.16.5 Forge ServerWorld 刻调度延后同步桥接 Mixin。
 */
@Mixin(ServerWorld.class)
public abstract class ServerLevelMixin {

    @Shadow
    @Final
    private MinecraftServer server;

    @Shadow
    public abstract ServerChunkProvider getChunkSource();

    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/server/ServerChunkProvider;tick(Ljava/util/function/BooleanSupplier;)V",
                    shift = At.Shift.BEFORE
            )
    )
    private void solosync$beginDeferEntitySync(BooleanSupplier haveTime, CallbackInfo ci) {
        boolean shouldDefer = SoloSyncConfig.get().deferEntitySyncAfterTick
                && this.server.isSingleplayer()
                && !this.server.isPublished();
        ServerChunkProvider source = this.getChunkSource();
        if (source instanceof DeferredEntitySyncAccessor) {
            ((DeferredEntitySyncAccessor) source).solosync$setDeferEntityTrackerTick(shouldDefer);
        }
    }

    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/server/ServerChunkProvider;tick(Ljava/util/function/BooleanSupplier;)V",
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$endDeferWindow(BooleanSupplier haveTime, CallbackInfo ci) {
        ServerChunkProvider source = this.getChunkSource();
        if (source instanceof DeferredEntitySyncAccessor) {
            ((DeferredEntitySyncAccessor) source).solosync$setDeferEntityTrackerTick(false);
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void solosync$flushDeferredEntitySync(BooleanSupplier haveTime, CallbackInfo ci) {
        ServerChunkProvider source = this.getChunkSource();
        if (source instanceof DeferredEntitySyncAccessor) {
            ((DeferredEntitySyncAccessor) source).solosync$flushDeferredEntityTrackerTick();
        }
    }
}
