/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.GhastRenderStateAccessor;
import io.github.speechlessmanbilibili.solosync.access.GhastSwellAccessor;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.entity.GhastRenderer;
import net.minecraft.client.renderer.entity.state.GhastRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Ghast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1.2 恶魂蓄力膨胀状态提取 Mixin（MC-165038）。
 */
@Mixin(GhastRenderer.class)
public abstract class GhastRendererMixin {

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/monster/Ghast;Lnet/minecraft/client/renderer/entity/state/GhastRenderState;F)V", at = @At("TAIL"))
    private void solosync$extractGhastChargeProgress(Ghast entity, GhastRenderState state, float partialTicks, CallbackInfo ci) {
        if (!(state instanceof GhastRenderStateAccessor stateAccessor)) {
            return;
        }
        if (!SoloSyncConfig.get().ghastChargeSwellAnimation || !(entity instanceof GhastSwellAccessor swell)) {
            stateAccessor.solosync$setChargeProgress(0.0f);
            return;
        }
        float interpolated = Mth.lerp(partialTicks, swell.solosync$getPrevChargeProgress(), swell.solosync$getChargeProgress());
        stateAccessor.solosync$setChargeProgress(interpolated);
    }
}
