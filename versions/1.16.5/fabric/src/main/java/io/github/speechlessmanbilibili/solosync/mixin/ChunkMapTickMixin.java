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
import org.spongepowered.asm.mixin.Shadow;

/**
 * 1.16.5 Fabric ChunkMap 实体追踪广播访问 Mixin。
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapTickMixin implements ChunkMapTickAccessor {

    @Shadow
    protected abstract void tick();

    @Override
    public void solosync$tickEntities() {
        this.tick();
    }
}
