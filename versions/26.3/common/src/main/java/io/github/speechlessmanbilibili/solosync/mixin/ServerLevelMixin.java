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
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/**
 * 26.3 ServerLevel 刻调度延后同步桥接 Mixin。
 * 仅在纯单人模式下将 ChunkMap 实体位置广播延后至实体刻与实体管理完成后执行。
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {

    @Shadow
    @Final
    private MinecraftServer server;

    @Shadow
    public abstract ServerChunkCache getChunkSource();

    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerChunkCache;tick(Ljava/util/function/BooleanSupplier;Z)V",
                    shift = At.Shift.BEFORE
            )
    )
    private void solosync$beginDeferEntitySync(BooleanSupplier haveTime, CallbackInfo ci) {
        boolean shouldDefer = SoloSyncConfig.get().deferEntitySyncAfterTick
                && this.server.isSingleplayer()
                && !this.server.isPublished();
        if (this.getChunkSource() instanceof DeferredEntitySyncAccessor accessor) {
            accessor.solosync$setDeferEntityTrackerTick(shouldDefer);
        }
    }

    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerChunkCache;tick(Ljava/util/function/BooleanSupplier;Z)V",
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$endDeferWindow(BooleanSupplier haveTime, CallbackInfo ci) {
        if (this.getChunkSource() instanceof DeferredEntitySyncAccessor accessor) {
            accessor.solosync$setDeferEntityTrackerTick(false);
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void solosync$flushDeferredEntitySync(BooleanSupplier haveTime, CallbackInfo ci) {
        if (this.getChunkSource() instanceof DeferredEntitySyncAccessor accessor) {
            accessor.solosync$flushDeferredEntityTrackerTick();
        }
    }
}
