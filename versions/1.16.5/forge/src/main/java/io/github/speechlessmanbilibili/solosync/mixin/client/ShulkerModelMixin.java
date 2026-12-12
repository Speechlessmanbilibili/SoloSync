/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.entity.model.ShulkerModel;
import net.minecraft.client.renderer.model.ModelRenderer;
import net.minecraft.entity.monster.ShulkerEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Forge 潜影贝头部旋转帧间平滑插值修复 Mixin（MC-201952）。
 */
@Mixin(ShulkerModel.class)
public abstract class ShulkerModelMixin<T extends ShulkerEntity> {

    @Shadow
    @Final
    private ModelRenderer head;

    @Inject(method = "setupAnim(Lnet/minecraft/entity/monster/ShulkerEntity;FFFFF)V", at = @At("TAIL"))
    private void solosync$smoothShulkerHeadTurn(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                                                float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!SoloSyncConfig.get().smoothHoglinAndShulkerAnimations) {
            return;
        }
        float partialTick = MathHelper.clamp(ageInTicks - (float) entity.tickCount, 0.0F, 1.0F);
        float interpHeadYaw = MathHelper.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot);
        float interpBodyYaw = MathHelper.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        this.head.yRot = MathHelper.wrapDegrees(interpHeadYaw - 180.0F - interpBodyYaw) * ((float) Math.PI / 180.0F);
    }
}
