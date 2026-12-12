/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.BlockableEventLoopAccessor;
import net.minecraft.util.thread.BlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 1.16.5 Fabric BlockableEventLoop 入站任务队列排空 Mixin。
 */
@Mixin(BlockableEventLoop.class)
public abstract class BlockableEventLoopMixin implements BlockableEventLoopAccessor {

    @Shadow
    protected abstract void runAllTasks();

    @Override
    public void solosync$runAllTasks() {
        this.runAllTasks();
    }
}
