/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 山羊冲撞低头动作局部刻插值访问器，由 {@code GoatMixin} 实现并供渲染提取阶段读取。
 */
public interface GoatRammingAccessor {

    /**
     * 按当前帧局部刻计算山羊冲撞低头俯仰角（单位为弧度）。
     */
    float solosync$getInterpolatedRammingXHeadRot(float partialTick);
}
