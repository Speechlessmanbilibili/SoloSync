/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.access;

import net.minecraft.network.NetworkManager;

import java.util.List;

/**
 * 1.12.2 NetworkSystem 内部连接列表访问接口，供纯单人内置服务端执行本地 Netty 栅栏同步。
 */
public interface NetworkSystemAccessor {

    /** 获取当前活跃的底层网络连接列表 */
    List<NetworkManager> solosync$getNetworkManagers();
}
