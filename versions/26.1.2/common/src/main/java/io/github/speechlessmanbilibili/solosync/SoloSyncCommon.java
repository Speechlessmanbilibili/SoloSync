/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;

import java.nio.file.Path;
import java.util.function.Predicate;

/**
 * SoloSync 26.1.2 跨加载器公共初始化入口。
 */
public final class SoloSyncCommon {

    private static volatile Predicate<String> modLoadedChecker = id -> false;
    private static volatile boolean initialized = false;

    private SoloSyncCommon() {
    }

    /**
     * 由具体加载器（Fabric 或 NeoForge）在模组初始化阶段调用，加载配置并注册模组探测回调。
     */
    public static synchronized void init(Path configDir, Predicate<String> modLoadedPredicate) {
        if (modLoadedPredicate != null) {
            modLoadedChecker = modLoadedPredicate;
        }
        if (!initialized) {
            SoloSyncConfig.load(configDir);
            initialized = true;
        }
    }

    /**
     * 仅注册模组探测回调而不生成 JSON 配置文件（供 NeoForge 原生 TOML 配置体系使用）。
     */
    public static synchronized void initModChecker(Predicate<String> modLoadedPredicate) {
        if (modLoadedPredicate != null) {
            modLoadedChecker = modLoadedPredicate;
        }
        initialized = true;
    }

    /**
     * 查询指定模组是否已加载（例如检测 Sodium）。
     */
    public static boolean isModLoaded(String modId) {
        return modLoadedChecker.test(modId);
    }
}
