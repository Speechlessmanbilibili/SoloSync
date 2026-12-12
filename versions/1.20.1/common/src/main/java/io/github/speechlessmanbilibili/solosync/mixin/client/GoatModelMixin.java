/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.GoatRammingAccessor;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.model.GoatModel;
import net.minecraft.world.entity.animal.goat.Goat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.20.1 山羊冲撞低头动作局部刻插值模型 Mixin。
 */
@Mixin(GoatModel.class)
public abstract class GoatModelMixin<T extends Goat> {

    @Redirect(
            method = "setupAnim(Lnet/minecraft/world/entity/animal/goat/Goat;FFFFF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/animal/goat/Goat;getRammingXHeadRot()F"
            )
    )
    private float solosync$interpolateGoatRammingHeadRot(Goat goat, T entity, float limbSwing,
                                                         float limbSwingAmount, float ageInTicks,
                                                         float netHeadYaw, float headPitch) {
        if (SoloSyncConfig.get().smoothGoatRammingAnimation && goat instanceof GoatRammingAccessor accessor) {
            float partialTick = ageInTicks - entity.tickCount;
            return accessor.solosync$getInterpolatedRammingXHeadRot(partialTick);
        }
        return goat.getRammingXHeadRot();
    }
}
