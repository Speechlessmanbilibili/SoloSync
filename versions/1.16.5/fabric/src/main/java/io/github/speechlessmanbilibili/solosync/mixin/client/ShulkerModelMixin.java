/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.model.ShulkerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Shulker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 潜影贝头部旋转帧间平滑插值修复 Mixin（MC-201952）。
 */
@Mixin(ShulkerModel.class)
public abstract class ShulkerModelMixin<T extends Shulker> {

    @Shadow
    @Final
    private ModelPart head;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/monster/Shulker;FFFFF)V", at = @At("TAIL"))
    private void solosync$smoothShulkerHeadTurn(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                                                float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!SoloSyncConfig.get().smoothHoglinAndShulkerAnimations) {
            return;
        }
        float partialTick = Mth.clamp(ageInTicks - (float) entity.tickCount, 0.0F, 1.0F);
        float interpHeadYaw = Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot);
        float interpBodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        this.head.yRot = Mth.wrapDegrees(interpHeadYaw - 180.0F - interpBodyYaw) * ((float) Math.PI / 180.0F);
    }
}
