/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.monster.SlimeEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Forge 史莱姆挤压形变插值修复 Mixin。
 */
@Mixin(SlimeEntity.class)
public abstract class SlimeMixin {

    @Shadow
    public float squish;

    @Shadow
    public float oSquish;

    @Unique
    private float solosync$prevSquish;

    @Inject(method = "tick", at = @At("HEAD"))
    private void solosync$capturePrevSquish(CallbackInfo ci) {
        this.solosync$prevSquish = this.squish;
    }

    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/MobEntity;tick()V"
            )
    )
    private void solosync$restoreTrueOldSquish(CallbackInfo ci) {
        if (SoloSyncConfig.get().interpolateSlimeSquish) {
            this.oSquish = this.solosync$prevSquish;
        }
    }
}
