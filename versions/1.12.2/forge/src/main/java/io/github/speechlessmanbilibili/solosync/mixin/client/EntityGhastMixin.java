/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.GhastSwellAccessor;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import net.minecraft.entity.monster.EntityGhast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * 1.12.2 恶魂客户端蓄力膨胀动画状态承载 Mixin（MC-165038）。
 * 由于 1.12.2 中 EntityGhast.isAttacking 带有 SideOnly(Side.CLIENT)，本 Mixin 仅在客户端注册。
 */
@Mixin(EntityGhast.class)
public abstract class EntityGhastMixin implements GhastSwellAccessor {

    @Unique
    private float solosync$prevChargeProgress = 0.0f;

    @Unique
    private float solosync$chargeProgress = 0.0f;

    @Shadow
    public abstract boolean isAttacking();

    @Override
    public void solosync$tickClientChargeSwell() {
        this.solosync$prevChargeProgress = this.solosync$chargeProgress;
        this.solosync$chargeProgress = MobAnimationMath.stepGhastCharge(this.solosync$chargeProgress, this.isAttacking());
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
