/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.monster.EntitySlime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 史莱姆挤压形变插值修复 Mixin。
 */
@Mixin(EntitySlime.class)
public abstract class EntitySlimeMixin {

    @Shadow
    public float squishFactor;

    @Shadow
    public float prevSquishFactor;

    @Unique
    private float solosync$prevSquish;

    @Inject(method = "onUpdate", at = @At("HEAD"))
    private void solosync$capturePrevSquish(CallbackInfo ci) {
        this.solosync$prevSquish = this.squishFactor;
    }

    @Inject(
            method = "onUpdate",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/EntityLiving;onUpdate()V"
            )
    )
    private void solosync$restoreTrueOldSquish(CallbackInfo ci) {
        if (SoloSyncConfig.get().interpolateSlimeSquish) {
            this.prevSquishFactor = this.solosync$prevSquish;
        }
    }
}
