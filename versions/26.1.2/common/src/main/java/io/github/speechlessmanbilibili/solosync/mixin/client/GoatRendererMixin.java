/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.GoatRammingAccessor;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.entity.GoatRenderer;
import net.minecraft.client.renderer.entity.state.GoatRenderState;
import net.minecraft.world.entity.animal.goat.Goat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 26.1.2 山羊冲撞低头动作局部刻插值渲染提取 Mixin。
 */
@Mixin(GoatRenderer.class)
public abstract class GoatRendererMixin {

    @Redirect(
            method = "extractRenderState(Lnet/minecraft/world/entity/animal/goat/Goat;Lnet/minecraft/client/renderer/entity/state/GoatRenderState;F)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/animal/goat/Goat;getRammingXHeadRot()F"
            )
    )
    private float solosync$interpolateGoatRammingHeadRot(Goat goat, Goat entityParam,
                                                         GoatRenderState state, float partialTick) {
        if (SoloSyncConfig.get().smoothGoatRammingAnimation && goat instanceof GoatRammingAccessor accessor) {
            return accessor.solosync$getInterpolatedRammingXHeadRot(partialTick);
        }
        return goat.getRammingXHeadRot();
    }
}
