/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.ElytraAnimStateAccessor;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.model.ElytraModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Fabric 鞘翅翅膀动画帧率无关平滑修复 Mixin（MC-194080）。
 * 原版按每次渲染调用固定乘以 0.1D，高刷新率下速度成倍加快且多通道渲染会重复推进；
 * 改用按真实帧间隔换算的帧率无关混合系数，在任意刷新率下呈现与 60 FPS 等价的柔和展开与收拢。
 */
@Mixin(ElytraModel.class)
public abstract class ElytraModelMixin<T extends LivingEntity> {

    @Unique
    private double solosync$activeElytraAlpha = 0.1D;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void solosync$prepareFramerateIndependentAlpha(T entity, float limbSwing, float limbSwingAmount,
                                                           float ageInTicks, float netHeadYaw, float headPitch,
                                                           CallbackInfo ci) {
        if (SoloSyncConfig.get().fixCapeSpawnAndElytraJitter && entity instanceof ElytraAnimStateAccessor) {
            this.solosync$activeElytraAlpha =
                    ((ElytraAnimStateAccessor) entity).solosync$sampleElytraSmoothAlpha(System.nanoTime());
        } else {
            this.solosync$activeElytraAlpha = 0.1D;
        }
    }

    @ModifyConstant(
            method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
            constant = @Constant(doubleValue = 0.1D)
    )
    private double solosync$applyFramerateIndependentAlpha(double original) {
        return this.solosync$activeElytraAlpha;
    }
}
