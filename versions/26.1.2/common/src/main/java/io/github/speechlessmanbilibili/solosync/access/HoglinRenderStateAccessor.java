/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 26.1.2 HoglinRenderState 扩展接口，携带按局部刻平滑插值后的攻击剩余刻数（MC-177259）。
 */
public interface HoglinRenderStateAccessor {

    float solosync$getSmoothAttackRemainingTicks();

    void solosync$setSmoothAttackRemainingTicks(float value);
}
