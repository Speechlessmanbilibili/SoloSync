/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiEnchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.12.2 附魔台 3D 书本动画修复 Mixin（MC-121719）。
 * 原版 GuiEnchantment.drawScreen 误以 mc.getTickLength() 覆盖 partialTicks，导致书本开合与翻页插值彻底失真；
 * 重定向为 mc.getRenderPartialTicks() 即可恢复丝滑动画。
 */
@Mixin(GuiEnchantment.class)
public abstract class GuiEnchantmentMixin {

    @Redirect(
            method = "drawScreen",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Minecraft;getTickLength()F"
            )
    )
    private float solosync$useRealPartialTicksForEnchantBook(Minecraft mc) {
        if (!SoloSyncConfig.get().fix112GuiEnchantmentAndHeadLerp) {
            return mc.getTickLength();
        }
        return mc.getRenderPartialTicks();
    }
}
