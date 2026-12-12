/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.entity.player.AbstractClientPlayerEntity;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.16.5 Forge 披风身体偏航局部刻插值修复 Mixin（MC-127749）。
 */
@Mixin(CapeLayer.class)
public abstract class CapeLayerMixin {

    @Redirect(
            method = "render(Lcom/mojang/blaze3d/matrix/MatrixStack;Lnet/minecraft/client/renderer/IRenderTypeBuffer;ILnet/minecraft/client/entity/player/AbstractClientPlayerEntity;FFFFFF)V",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/entity/player/AbstractClientPlayerEntity;yBodyRot:F",
                    opcode = Opcodes.GETFIELD
            )
    )
    private float solosync$interpolateCapeBodyYaw(AbstractClientPlayerEntity target, MatrixStack poseStack,
                                                  IRenderTypeBuffer buffer, int packedLight,
                                                  AbstractClientPlayerEntity player, float limbSwing,
                                                  float limbSwingAmount, float partialTicks,
                                                  float ageInTicks, float netHeadYaw, float headPitch) {
        if (!SoloSyncConfig.get().fixCapeSpawnAndElytraJitter) {
            return target.yBodyRot;
        }
        return MobAnimationMath.rotLerp(partialTicks, target.yBodyRotO, target.yBodyRot);
    }
}
