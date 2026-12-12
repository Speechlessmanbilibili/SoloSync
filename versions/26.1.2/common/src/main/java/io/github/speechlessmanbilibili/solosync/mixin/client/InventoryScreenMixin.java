/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 26.1.2 背包与坐骑栏 3D 实体预览真实局部刻插值修复 Mixin（MC-265935 与 MC-270630）。
 */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {

    @Redirect(
            method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;",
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
