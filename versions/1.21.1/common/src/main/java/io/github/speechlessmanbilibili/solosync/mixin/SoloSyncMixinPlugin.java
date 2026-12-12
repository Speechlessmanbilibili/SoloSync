/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * SoloSync 1.21.1 Mixin 兼容避让插件。
 * 在检测到已对 Mth.sin/cos 实施 @Overwrite 或类替换的第三方数学优化模组（如 Lithium、Radium、OptiFine、BetterFps）时，
 * 自动跳过 MthSinCosMixin，避免启动期 Mixin 注入冲突。
 */
public final class SoloSyncMixinPlugin implements IMixinConfigPlugin {

    private static final String[] SINE_LUT_CONFLICT_CLASSES = {
            "optifine/OptiFineTweaker.class",
            "net/caffeinemc/mods/lithium/mixin/math/sine_lut/MthMixin.class",
            "net/caffeinemc/mods/lithium/common/util/math/CompactSineLUT.class",
            "me/jellysquid/mods/lithium/mixin/math/sine_lut/MixinMathHelper.class",
            "me/jellysquid/mods/lithium/common/util/math/CompactSineLUT.class",
            "com/abdelaziz/canary/common/util/math/CompactSineLUT.class",
            "com/github/guilhermerodrigues/betterfps/BetterFps.class"
    };

    private boolean hasSineLutConflict;

    @Override
    public void onLoad(String mixinPackage) {
        ClassLoader cl = SoloSyncMixinPlugin.class.getClassLoader();
        for (String res : SINE_LUT_CONFLICT_CLASSES) {
            if (cl != null && cl.getResource(res) != null) {
                this.hasSineLutConflict = true;
                break;
            }
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (this.hasSineLutConflict && mixinClassName.endsWith(".MthSinCosMixin")) {
            return false;
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
