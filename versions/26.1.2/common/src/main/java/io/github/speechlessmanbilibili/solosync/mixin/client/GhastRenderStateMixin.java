/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.GhastRenderStateAccessor;
import net.minecraft.client.renderer.entity.state.GhastRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 26.1.2 GhastRenderState 蓄力膨胀进度承载 Mixin。
 */
@Mixin(GhastRenderState.class)
public abstract class GhastRenderStateMixin implements GhastRenderStateAccessor {

    @Unique
    private float solosync$chargeProgress = 0.0f;

    @Override
    public float solosync$getChargeProgress() {
        return this.solosync$chargeProgress;
    }

    @Override
    public void solosync$setChargeProgress(float progress) {
        this.solosync$chargeProgress = progress;
    }
}
