/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.ElytraAnimStateAccessor;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import net.minecraft.client.entity.player.AbstractClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 1.16.5 Forge 客户端玩家鞘翅渲染时间戳记录 Mixin，用于实现帧率无关平滑插值（MC-194080）。
 */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerElytraMixin implements ElytraAnimStateAccessor {

    /** 60 FPS 参考帧率下的原版鞘翅翅膀混合系数 */
    private static final double VANILLA_ELYTRA_ALPHA_60FPS = 0.1D;

    @Unique
    private boolean solosync$hasLastElytraAnimNanos = false;

    @Unique
    private long solosync$lastElytraAnimNanos = 0L;

    @Override
    public double solosync$sampleElytraSmoothAlpha(long nowNanos) {
        if (!this.solosync$hasLastElytraAnimNanos) {
            this.solosync$hasLastElytraAnimNanos = true;
            this.solosync$lastElytraAnimNanos = nowNanos;
            return VANILLA_ELYTRA_ALPHA_60FPS;
        }
        long dtNanos = nowNanos - this.solosync$lastElytraAnimNanos;
        if (dtNanos <= 0L) {
            return 0.0D;
        }
        this.solosync$lastElytraAnimNanos = nowNanos;
        return MobAnimationMath.computeFramerateIndependentLerpAlpha(
                VANILLA_ELYTRA_ALPHA_60FPS, dtNanos / 1_000_000_000.0D
        );
    }
}
