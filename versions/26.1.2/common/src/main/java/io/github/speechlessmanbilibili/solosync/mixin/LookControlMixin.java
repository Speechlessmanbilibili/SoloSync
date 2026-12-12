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
import net.minecraft.world.entity.ai.control.LookControl;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 26.1.2 生物头部转向平滑减速缓停 Mixin。
 * 在 26.x 中 rotateTowards 已上提为 Control 接口默认方法，故在 LookControl 上显式覆写以精确拦截头部转向。
 */
@Mixin(LookControl.class)
public abstract class LookControlMixin implements Control {

    @Override
    public float rotateTowards(float fromAngle, float toAngle, float maxRot) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.smoothMobHeadRotation) {
            float diff = Mth.degreesDifference(fromAngle, toAngle);
            return fromAngle + Mth.clamp(diff, -maxRot, maxRot);
        }
        return MobAnimationMath.stepEasedHeadRotation(fromAngle, toAngle, maxRot, cfg.mobHeadSlowZoneDegrees);
    }
}
