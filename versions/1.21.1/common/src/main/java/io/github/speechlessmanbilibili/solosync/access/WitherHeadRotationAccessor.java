/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 凋灵副头上一刻旋转角访问接口，用于客户端模型按局部刻连续插值。
 */
public interface WitherHeadRotationAccessor {

    /**
     * 获取指定副头（0 或 1）上一刻的偏航角。
     */
    float solosync$getPrevHeadYRot(int headIndex);

    /**
     * 获取指定副头（0 或 1）上一刻的俯仰角。
     */
    float solosync$getPrevHeadXRot(int headIndex);
}
