/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.ConnectionChannelAccessor;
import io.netty.channel.Channel;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 1.16.5 Fabric Netty Connection 底层通道访问 Mixin。
 */
@Mixin(Connection.class)
public abstract class ConnectionChannelMixin implements ConnectionChannelAccessor {

    @Shadow
    private Channel channel;

    @Override
    public Channel solosync$getChannel() {
        return this.channel;
    }
}
