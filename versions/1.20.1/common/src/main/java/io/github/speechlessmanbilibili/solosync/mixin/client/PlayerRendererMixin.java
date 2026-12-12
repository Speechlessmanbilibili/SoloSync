/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.20.1 玩家游泳与滑翔俯仰角平滑插值 Mixin（MC-262804）。
 * 为 setupRotations 中读取 getXRot() 的滑翔与游泳两处分支统一补齐 partialTicks 插值，消除视角俯仰抽搐。
 */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {

    @Redirect(
            method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/AbstractClientPlayer;getXRot()F"
            )
    )
    private float solosync$interpolateSwimmingPitch(AbstractClientPlayer target, AbstractClientPlayer player,
                                                    PoseStack poseStack, float ageInTicks,
                                                    float rotationYaw, float partialTicks) {
        if (!SoloSyncConfig.get().smoothSwimPitchTransition) {
            return target.getXRot();
        }
        return Mth.lerp(partialTicks, target.xRotO, target.getXRot());
    }
}
