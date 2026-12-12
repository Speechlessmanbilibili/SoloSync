/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

/**
 * 1.12.2 凋灵副头历史旋转角访问接口。
 */
public interface WitherHeadRotationAccessor {

    float solosync$getPrevHeadYRot(int headIndex);

    float solosync$getPrevHeadXRot(int headIndex);
}
