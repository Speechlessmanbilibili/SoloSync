/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 26.1.2 GhastRenderState 扩展接口，携带按局部刻插值后的蓄力膨胀进度。
 */
public interface GhastRenderStateAccessor {

    float solosync$getChargeProgress();

    void solosync$setChargeProgress(float progress);
}
