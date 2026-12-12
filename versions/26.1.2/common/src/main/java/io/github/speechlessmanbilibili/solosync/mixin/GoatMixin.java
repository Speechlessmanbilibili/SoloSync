/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.GoatRammingAccessor;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import net.minecraft.world.entity.animal.goat.Goat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1.2 山羊冲撞低头历史刻记录 Mixin，用于在渲染阶段对 lowerHeadTick 补齐局部刻平滑插值。
 */
@Mixin(Goat.class)
public abstract class GoatMixin implements GoatRammingAccessor {

    @Shadow
    private int lowerHeadTick;

    @Unique
    private int solosync$prevLowerHeadTick;

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void solosync$recordPrevLowerHeadTick(CallbackInfo ci) {
        this.solosync$prevLowerHeadTick = this.lowerHeadTick;
    }

    @Override
    public float solosync$getInterpolatedRammingXHeadRot(float partialTick) {
        float maxDegrees = ((Goat) (Object) this).isBaby()
                ? MobAnimationMath.GOAT_RAMMING_BABY_MAX_DEGREES
                : MobAnimationMath.GOAT_RAMMING_MAX_DEGREES;
        return MobAnimationMath.computeGoatRammingHeadRotRad(
                this.solosync$prevLowerHeadTick, this.lowerHeadTick, partialTick, maxDegrees
        );
    }
}
