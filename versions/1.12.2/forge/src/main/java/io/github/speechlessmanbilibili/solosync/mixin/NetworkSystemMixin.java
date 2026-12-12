/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.NetworkSystemAccessor;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.NetworkSystem;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

/**
 * 1.12.2 NetworkSystem 内部连接列表访问 Mixin。
 */
@Mixin(NetworkSystem.class)
public abstract class NetworkSystemMixin implements NetworkSystemAccessor {

    @Shadow
    @Final
    private List<NetworkManager> networkManagers;

    @Override
    public List<NetworkManager> solosync$getNetworkManagers() {
        return this.networkManagers;
    }
}
