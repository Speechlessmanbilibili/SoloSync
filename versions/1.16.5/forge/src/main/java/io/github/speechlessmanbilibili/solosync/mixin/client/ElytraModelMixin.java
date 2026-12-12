/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.ElytraAnimStateAccessor;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.entity.model.ElytraModel;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Forge 鞘翅翅膀动画帧率无关平滑修复 Mixin（MC-194080）。
 */
@Mixin(ElytraModel.class)
public abstract class ElytraModelMixin<T extends LivingEntity> {

    @Unique
    private double solosync$activeElytraAlpha = 0.1D;

    @Inject(method = "setupAnim(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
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
            method = "setupAnim(Lnet/minecraft/entity/LivingEntity;FFFFF)V",
            constant = @Constant(doubleValue = 0.1D)
    )
    private double solosync$applyFramerateIndependentAlpha(double original) {
        return this.solosync$activeElytraAlpha;
    }
}
