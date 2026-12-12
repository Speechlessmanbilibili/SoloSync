/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 1.21.1 附魔台 3D 翻页书局部刻错传修复 Mixin（MC-273464）。
 * 仅在真正按游戏局部刻插值的附魔台书本渲染处替换为真实游戏局部刻，
 * 同时兼容 Fabric 与 NeoForge 补丁且不干扰主菜单全景图及实时帧增量动画。
 */
@Mixin(EnchantmentScreen.class)
public abstract class EnchantmentScreenMixin {

    @ModifyVariable(method = "renderBook", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float solosync$useGameTimePartialTickForBook(float originalPartialTick) {
        if (!SoloSyncConfig.get().fixScreenRenderPartialTick) {
            return originalPartialTick;
        }
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }
}
