/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

import net.minecraft.core.PositionAndRotation;

/**
 * 26.3 SteppedInterpolationHandler.InterpolationData 状态机热修接口（MC-311974 与 MC-311976）。
 * 用于将原版“先采样后步进”修正为“先步进后采样”并在到达末段边界时及时清理状态。
 */
public interface SteppedInterpolationDataAccessor {

    /**
     * 先按有效速率推进插值进度，再采样目标位置与旋转角并在末段耗尽时及时弹出队列。
     *
     * @param tick               当前相对刻速
     * @param interpolationSteps 插值窗口刻数
     * @return 本刻计算得到的新位置与旋转角
     */
    PositionAndRotation solosync$advanceAndSample(float tick, int interpolationSteps);
}
