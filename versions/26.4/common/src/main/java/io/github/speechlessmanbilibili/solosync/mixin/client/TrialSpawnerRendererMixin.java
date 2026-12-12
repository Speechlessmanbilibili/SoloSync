/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.blockentity.TrialSpawnerRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 26.4 刷怪笼与试炼刷怪笼展示生物局部刻防抽搐 Mixin（MC-111339）。
 * 两个渲染器均共用 TrialSpawnerRenderer.extractSpawnerData：展示生物不运行逻辑刻，
 * 提取渲染状态时固定传入 0.0F 以消除抖动，同时不影响笼内旋转角的平滑插值。
 */
@Mixin(TrialSpawnerRenderer.class)
public abstract class TrialSpawnerRendererMixin {

    @Redirect(
            method = "extractSpawnerData",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;extractEntity(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"
            )
    )
    private static EntityRenderState solosync$extractUntickedSpawnerMobAtZeroPartialTick(
            EntityRenderDispatcher dispatcher, Entity entity, float partialTick) {
        float effectivePartialTick = SoloSyncConfig.get().smoothSpawnerMobSpin ? 0.0F : partialTick;
        return dispatcher.extractEntity(entity, effectivePartialTick);
    }
}
