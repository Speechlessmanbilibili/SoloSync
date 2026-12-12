/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 26.4 背包、坐骑与界面 3D 实体预览真实局部刻插值修复 Mixin（MC-265935 与 MC-270630）。
 * 26.4 将背包等界面的实体预览抽取统一迁入 EntityPortraitWidget.extractRenderState，仍硬编码传入 1.0F 局部刻，此处替换为实时局部刻。
 */
@Mixin(EntityPortraitWidget.class)
public abstract class EntityPortraitWidgetMixin {

    @Redirect(
            method = "extractRenderState(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"
            )
    )
    private static <T extends Entity, S extends EntityRenderState> S solosync$extractWithRealtimePartialTick(
            EntityRenderer<T, S> renderer, T entity, float hardcodedPartialTick) {
        if (!SoloSyncConfig.get().smoothInventoryEntityPreview) {
            return renderer.createRenderState(entity, hardcodedPartialTick);
        }
        Minecraft mc = Minecraft.getInstance();
        boolean ignoreFreeze = entity.level() == null || !entity.level().tickRateManager().isEntityFrozen(entity);
        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(ignoreFreeze);
        return renderer.createRenderState(entity, partialTick);
    }
}
