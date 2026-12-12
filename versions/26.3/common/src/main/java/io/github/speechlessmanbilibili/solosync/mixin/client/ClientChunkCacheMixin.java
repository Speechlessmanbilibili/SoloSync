/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.3 客户端区块卸载清理 Mixin。
 * 当客户端卸载区块列时立即清理该区块内的下落方块补绘条目，杜绝卸载后残影滞留与区块键残留。
 */
@Mixin(ClientChunkCache.class)
public abstract class ClientChunkCacheMixin {

    @Shadow
    @Final
    private ClientLevel level;

    @Inject(method = "drop", at = @At("TAIL"))
    private void solosync$onChunkDropped(ChunkPos pos, CallbackInfo ci) {
        if (pos != null) {
            SoloSyncClientRuntime.onClientChunkUnloaded(this.level, pos.x(), pos.z());
        }
    }
}
