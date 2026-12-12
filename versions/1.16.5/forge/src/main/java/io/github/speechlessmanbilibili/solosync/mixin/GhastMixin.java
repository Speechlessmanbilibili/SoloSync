/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.GhastSwellAccessor;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import net.minecraft.entity.monster.GhastEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * 1.16.5 Forge 恶魂客户端蓄力膨胀动画状态承载 Mixin（MC-165038）。
 */
@Mixin(GhastEntity.class)
public abstract class GhastMixin implements GhastSwellAccessor {

    @Unique
    private float solosync$prevChargeProgress = 0.0f;

    @Unique
    private float solosync$chargeProgress = 0.0f;

    @Shadow
    public abstract boolean isCharging();

    @Override
    public void solosync$tickClientChargeSwell() {
        this.solosync$prevChargeProgress = this.solosync$chargeProgress;
        this.solosync$chargeProgress = MobAnimationMath.stepGhastCharge(this.solosync$chargeProgress, this.isCharging());
    }

    @Override
    public float solosync$getPrevChargeProgress() {
        return this.solosync$prevChargeProgress;
    }

    @Override
    public float solosync$getChargeProgress() {
        return this.solosync$chargeProgress;
    }
}
