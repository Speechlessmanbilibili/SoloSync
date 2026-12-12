/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.entity.player.AbstractClientPlayerEntity;
import net.minecraft.client.renderer.entity.PlayerRenderer;
import net.minecraft.util.math.MathHelper;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.16.5 Forge 玩家游泳与滑翔俯仰角平滑插值 Mixin（MC-262804）。
 * 为 setupRotations 中读取 AbstractClientPlayerEntity.xRot 的滑翔与游泳两处分支统一补齐 partialTicks 插值。
 */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {

    @Redirect(
            method = "setupRotations(Lnet/minecraft/client/entity/player/AbstractClientPlayerEntity;Lcom/mojang/blaze3d/matrix/MatrixStack;FFF)V",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/entity/player/AbstractClientPlayerEntity;xRot:F",
                    opcode = Opcodes.GETFIELD
            )
    )
    private float solosync$interpolateSwimmingPitch(AbstractClientPlayerEntity target,
                                                    AbstractClientPlayerEntity player,
                                                    MatrixStack poseStack, float ageInTicks,
                                                    float rotationYaw, float partialTicks) {
        if (!SoloSyncConfig.get().smoothSwimPitchTransition) {
            return target.xRot;
        }
        return MathHelper.lerp(partialTicks, target.xRotO, target.xRot);
    }
}
