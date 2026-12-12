/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.control.Control;
import net.minecraft.world.entity.ai.control.StandardLookControl;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 26.4 生物头部转向平滑减速缓停 Mixin。
 * 在 26.4 中原版 LookControl 抽离为接口，默认实现迁移至 StandardLookControl，故在此显式覆写 Control.rotateTowards 以精确拦截头部转向。
 */
@Mixin(StandardLookControl.class)
public abstract class LookControlMixin implements Control {

    @Override
    public float rotateTowards(float fromAngle, float toAngle, float maxRot) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.smoothMobHeadRotation) {
            float diff = Mth.degreesDifference(fromAngle, toAngle);
            return fromAngle + Math.clamp(diff, -maxRot, maxRot);
        }
        return MobAnimationMath.stepEasedHeadRotation(fromAngle, toAngle, maxRot, cfg.mobHeadSlowZoneDegrees);
    }
}
