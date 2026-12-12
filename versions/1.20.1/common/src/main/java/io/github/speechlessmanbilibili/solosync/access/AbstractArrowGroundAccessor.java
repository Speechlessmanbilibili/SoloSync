/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 1.20.1 AbstractArrow 落地静止状态只读访问接口，供实体类型分流 LOD 识别插地箭矢并保持原版 20 刻周期。
 */
public interface AbstractArrowGroundAccessor {

    /** 返回当前箭矢或三叉戟是否已插在方块上静止 */
    boolean solosync$isInGround();
}
