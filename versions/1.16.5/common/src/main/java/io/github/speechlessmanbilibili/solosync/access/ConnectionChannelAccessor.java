/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

import io.netty.channel.Channel;

/**
 * Netty Connection / NetworkManager 底层通道访问器，供 1.16.5 纯单人内置服务端执行本地事件循环栅栏同步。
 */
public interface ConnectionChannelAccessor {

    /** 获取当前网络连接的底层 Netty Channel（连接未激活或已关闭时可能为 null） */
    Channel solosync$getChannel();
}
