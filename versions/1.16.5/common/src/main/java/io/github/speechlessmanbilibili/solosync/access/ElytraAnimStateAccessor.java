/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 1.16.5 客户端玩家鞘翅帧率无关平滑插值状态访问器（修复 MC-194080）。
 */
public interface ElytraAnimStateAccessor {

    /**
     * 基于两次渲染间隔计算当前帧鞘翅翅膀插值混合比例，避免高刷屏过度抽搐或同帧多通道重复步进。
     */
    double solosync$sampleElytraSmoothAlpha(long nowNanos);
}
