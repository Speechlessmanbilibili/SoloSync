/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.HoglinRenderStateAccessor;
import net.minecraft.client.renderer.entity.state.HoglinRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 26.1.2 HoglinRenderState 浮点攻击动画剩余刻承载 Mixin（MC-177259）。
 */
@Mixin(HoglinRenderState.class)
public abstract class HoglinRenderStateMixin implements HoglinRenderStateAccessor {

    @Unique
    private float solosync$smoothAttackRemainingTicks = 0.0f;

    @Override
    public float solosync$getSmoothAttackRemainingTicks() {
        return this.solosync$smoothAttackRemainingTicks;
    }

    @Override
    public void solosync$setSmoothAttackRemainingTicks(float value) {
        this.solosync$smoothAttackRemainingTicks = value;
    }
}
