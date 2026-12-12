/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.ChunkMapTickAccessor;
import io.github.speechlessmanbilibili.solosync.access.DeferredEntitySyncAccessor;
import net.minecraft.world.server.ChunkManager;
import net.minecraft.world.server.ServerChunkProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.16.5 Forge 服务端区块缓存实体追踪延后 Mixin。
 */
@Mixin(ServerChunkProvider.class)
public abstract class ServerChunkCacheMixin implements DeferredEntitySyncAccessor {

    @Shadow
    @Final
    public ChunkManager chunkMap;

    @Unique
    private boolean solosync$deferEntityTrackerTick = false;

    @Unique
    private boolean solosync$entityTrackerTickDeferred = false;

    @Redirect(
            method = "tickChunks",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/server/ChunkManager;tick()V"
            )
    )
    private void solosync$maybeDeferChunkMapEntityTick(ChunkManager map) {
        if (this.solosync$deferEntityTrackerTick) {
            this.solosync$entityTrackerTickDeferred = true;
            return;
        }
        if (map instanceof ChunkMapTickAccessor) {
            ((ChunkMapTickAccessor) map).solosync$tickEntities();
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
            if (this.chunkMap instanceof ChunkMapTickAccessor) {
                ((ChunkMapTickAccessor) this.chunkMap).solosync$tickEntities();
            }
        }
    }
}
