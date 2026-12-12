/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

import java.util.List;

/**
 * 服务端网络连接管理器内部连接列表访问接口，供 1.16.5 纯单人内置服务端执行本地 Netty 栅栏同步。
 */
public interface ServerConnectionListAccessor {

    /** 返回底层连接列表引用（遍历时需对其加锁或先复制快照） */
    List<?> solosync$getConnections();
}
