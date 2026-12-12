/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.SteppedInterpolationDataAccessor;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.core.PositionAndRotation;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.LinkedList;

/**
 * 26.3 分段步进插值数据状态机热修 Mixin（MC-311974 与 MC-311976）。
 * 修复原版三处核心状态机漏洞：
 * <ol>
 *   <li>setStartingPoint 误将 currentStepTicks 置为 1.0F 且未清空残留 remainingTicks，改为归零。</li>
 *   <li>reset 漏清 currentStepTicks，补全清零。</li>
 *   <li>提供先步进后采样的原子步骤，并在剩余步进刻归零时即时清空末段队列并对齐最终目标状态。</li>
 * </ol>
 */
@Mixin(targets = "net.minecraft.world.entity.SteppedInterpolationHandler$InterpolationData")
public abstract class SteppedInterpolationDataMixin implements SteppedInterpolationDataAccessor {

    /** 浮点比较容差，防止浮点舍入误差阻止末段弹出 */
    private static final float STEP_COMPLETION_EPSILON = 1.0e-4f;

    @Shadow
    @Final
    private LinkedList<?> remainingSteps;

    @Shadow
    private float currentStepTicks;

    @Shadow
    private float remainingTicks;

    @Shadow
    private float interpolationSpeed;

    @Shadow
    private void advance(float ticks, int interpolationSteps) {
    }

    @Shadow
    private PositionAndRotation getNewPositionAndRotation() {
        throw new AssertionError();
    }

    @Inject(method = "setStartingPoint", at = @At("TAIL"))
    private void solosync$fixStartingPointZeroTicks(Vec3 position, float yRot, float xRot, CallbackInfo ci) {
        if (SoloSyncConfig.get().fix263StepInterpolationStutter) {
            this.currentStepTicks = 0.0F;
            this.remainingTicks = 0.0F;
        }
    }

    @Inject(method = "reset", at = @At("TAIL"))
    private void solosync$fixResetClearsStepTicks(CallbackInfo ci) {
        if (SoloSyncConfig.get().fix263StepInterpolationStutter) {
            this.currentStepTicks = 0.0F;
        }
    }

    @Override
    public PositionAndRotation solosync$advanceAndSample(float tick, int interpolationSteps) {
        int safeWindow = Math.max(1, interpolationSteps);
        this.advance(tick, safeWindow);
        PositionAndRotation sampled = this.getNewPositionAndRotation();
        if (this.remainingTicks <= STEP_COMPLETION_EPSILON && !this.remainingSteps.isEmpty()) {
            this.remainingSteps.clear();
            this.remainingTicks = 0.0F;
            this.currentStepTicks = 0.0F;
            this.interpolationSpeed = 1.0F;
            // 末段浮点余量被清空时直接返回最终目标位置与朝向，保证实体精确落位无亚像素偏差
            return (PositionAndRotation) (Object) this;
        }
        return sampled;
    }
}
