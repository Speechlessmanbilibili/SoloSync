/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.16.5 Fabric 披风身体偏航局部刻插值修复 Mixin（MC-127749）。
 * 原版 1.16.5 误写为 {@code yBodyRotO + (yBodyRot - yBodyRotO)} 而漏乘 partialTicks，
 * 重定向读取 yBodyRot 返回按最短路径插值后的角度即可无缝还原平滑转动并消除 360 度跨越跳变。
 */
@Mixin(CapeLayer.class)
public abstract class CapeLayerMixin {

    @Redirect(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/player/AbstractClientPlayer;yBodyRot:F",
                    opcode = Opcodes.GETFIELD
            )
    )
    private float solosync$interpolateCapeBodyYaw(AbstractClientPlayer target, PoseStack poseStack,
                                                  MultiBufferSource buffer, int packedLight,
                                                  AbstractClientPlayer player, float limbSwing,
                                                  float limbSwingAmount, float partialTicks,
                                                  float ageInTicks, float netHeadYaw, float headPitch) {
        if (!SoloSyncConfig.get().fixCapeSpawnAndElytraJitter) {
            return target.yBodyRot;
        }
        return MobAnimationMath.rotLerp(partialTicks, target.yBodyRotO, target.yBodyRot);
    }
}
