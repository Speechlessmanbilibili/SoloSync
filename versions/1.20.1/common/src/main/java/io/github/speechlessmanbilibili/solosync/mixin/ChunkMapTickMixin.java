/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.ChunkMapTickAccessor;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 1.20.1 ChunkMap 实体追踪广播方法安全调用 Mixin。
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapTickMixin implements ChunkMapTickAccessor {

    @Invoker("tick")
    protected abstract void solosync$invokeTick();

    @Override
    public void solosync$tickEntities() {
        this.solosync$invokeTick();
    }
}
