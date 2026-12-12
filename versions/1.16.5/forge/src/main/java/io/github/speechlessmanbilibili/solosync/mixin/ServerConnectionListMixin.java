/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.ServerConnectionListAccessor;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.NetworkSystem;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

/**
 * 1.16.5 Forge NetworkSystem 内部连接列表访问 Mixin。
 */
@Mixin(NetworkSystem.class)
public abstract class ServerConnectionListMixin implements ServerConnectionListAccessor {

    @Shadow
    @Final
    private List<NetworkManager> connections;

    @Override
    public List<?> solosync$getConnections() {
        return this.connections;
    }
}
