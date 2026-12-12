/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.HoglinRenderStateAccessor;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.entity.AbstractHoglinRenderer;
import net.minecraft.client.renderer.entity.state.HoglinRenderState;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.hoglin.HoglinBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1.2 疣猪兽与僵尸疣猪兽攻击动画局部刻提取 Mixin（MC-177259）。
 */
@Mixin(AbstractHoglinRenderer.class)
public abstract class AbstractHoglinRendererMixin<T extends Mob & HoglinBase> {

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Mob;Lnet/minecraft/client/renderer/entity/state/HoglinRenderState;F)V", at = @At("TAIL"))
    private void solosync$extractSmoothAttackRemaining(T entity, HoglinRenderState state, float partialTicks, CallbackInfo ci) {
        if (!(state instanceof HoglinRenderStateAccessor accessor)) {
            return;
        }
        int remaining = entity.getAttackAnimationRemainingTicks();
        if (!SoloSyncConfig.get().smoothHoglinAndShulkerAnimations || remaining <= 0) {
            accessor.solosync$setSmoothAttackRemainingTicks(remaining);
            return;
        }
        accessor.solosync$setSmoothAttackRemainingTicks(Math.max(0.0f, (float) remaining - partialTicks));
    }
}
