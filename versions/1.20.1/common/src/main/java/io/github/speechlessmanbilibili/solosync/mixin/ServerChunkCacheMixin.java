/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.ChunkMapTickAccessor;
import io.github.speechlessmanbilibili.solosync.access.DeferredEntitySyncAccessor;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.20.1 服务端区块缓存实体追踪延后 Mixin。
 * 1.20.1 的 ChunkMap.tick() 位于 ServerChunkCache.tickChunks() 内（含调试世界与常规世界两处调用）。
 */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheMixin implements DeferredEntitySyncAccessor {

    @Shadow
    @Final
    public ChunkMap chunkMap;

    @Unique
    private boolean solosync$deferEntityTrackerTick = false;

    @Unique
    private boolean solosync$entityTrackerTickDeferred = false;

    @Redirect(
            method = "tickChunks",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ChunkMap;tick()V"
            )
    )
    private void solosync$maybeDeferChunkMapEntityTick(ChunkMap map) {
        if (this.solosync$deferEntityTrackerTick) {
            this.solosync$entityTrackerTickDeferred = true;
            return;
        }
        if (map instanceof ChunkMapTickAccessor accessor) {
            accessor.solosync$tickEntities();
        }
    }

    @Override
    public void solosync$setDeferEntityTrackerTick(boolean defer) {
        this.solosync$deferEntityTrackerTick = defer;
    }

    @Override
    public void solosync$flushDeferredEntityTrackerTick() {
        this.solosync$deferEntityTrackerTick = false;
        if (this.solosync$entityTrackerTickDeferred) {
            this.solosync$entityTrackerTickDeferred = false;
            if (this.chunkMap instanceof ChunkMapTickAccessor accessor) {
                accessor.solosync$tickEntities();
            }
        }
    }
}
