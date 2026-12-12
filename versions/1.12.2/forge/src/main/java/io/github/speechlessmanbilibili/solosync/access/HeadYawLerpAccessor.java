/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 1.12.2 客户端实体头部偏航平滑插值访问器（修复 MC-105139）。
 */
public interface HeadYawLerpAccessor {

    /**
     * 以指定刻数将客户端实体头部偏航平滑插值至目标角度。
     */
    void solosync$lerpHeadTo(float targetYaw, int steps);

    /**
     * 取消当前挂起的头部偏航插值（用于切入单人 1 刻直达档位时避免残留步数覆盖新包）。
     */
    void solosync$cancelHeadLerp();
}
