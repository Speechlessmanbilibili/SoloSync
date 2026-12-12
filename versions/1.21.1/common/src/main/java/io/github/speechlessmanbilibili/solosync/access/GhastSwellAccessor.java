/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 恶魂客户端蓄力膨胀动画状态访问接口。
 */
public interface GhastSwellAccessor {

    /**
     * 客户端每刻推进恶魂的蓄力膨胀进度。
     */
    void solosync$tickClientChargeSwell();

    /**
     * 获取上一刻的蓄力进度，用于帧内局部刻插值。
     */
    float solosync$getPrevChargeProgress();

    /**
     * 获取当前刻的蓄力进度，范围 [0.0f, 1.0f]。
     */
    float solosync$getChargeProgress();
}
