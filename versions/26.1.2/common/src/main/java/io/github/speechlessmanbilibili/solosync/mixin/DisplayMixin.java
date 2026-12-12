/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1.2 展示实体（Display）变换与位置插值同步修复 Mixin（MC-295859 与 MC-280245）。
 * <ul>
 *   <li>在 tick() 更新渲染状态前，用旧变换的精确刻边界解析进度取代陈旧帧缓存 lastProgress，消除帧率波动或出视锥剔除导致的回弹（MC-280245）。</li>
 *   <li>当变换矩阵字段在旧插值结束后再次更新但同值 start_interpolation 未触发标脏时，自动重设起始刻与 teleport_duration 同步展开（MC-295859）。</li>
 * </ul>
 */
@Mixin(Display.class)
public abstract class DisplayMixin {

    @Shadow
    @Final
    private static EntityDataAccessor<?> DATA_TRANSLATION_ID;

    @Shadow
    @Final
    private static EntityDataAccessor<?> DATA_SCALE_ID;

    @Shadow
    @Final
    private static EntityDataAccessor<?> DATA_LEFT_ROTATION_ID;

    @Shadow
    @Final
    private static EntityDataAccessor<?> DATA_RIGHT_ROTATION_ID;

    @Shadow
    private long interpolationStartClientTick;

    @Shadow
    private int interpolationDuration;

    @Shadow
    private float lastProgress;

    @Shadow
    protected boolean updateRenderState;

    @Shadow
    private boolean updateStartTick;

    @Shadow
    private boolean updateInterpolationDuration;

    @Shadow
    private Display.RenderState renderState;

    @Invoker("getTransformationInterpolationDuration")
    protected abstract int solosync$getTransformationInterpolationDuration();

    @Invoker("getTransformationInterpolationDelay")
    protected abstract int solosync$getTransformationInterpolationDelay();

    @Unique
    private boolean solosync$transformDirty = false;

    @Inject(method = "onSyncedDataUpdated", at = @At("TAIL"))
    private void solosync$trackTransformDataUpdate(EntityDataAccessor<?> data, CallbackInfo ci) {
        // 仅监听真实变换矩阵字段，避免仅修改亮度、阴影半径与持续时长时误重设变换起始刻
        if (DATA_TRANSLATION_ID.equals(data)
                || DATA_SCALE_ID.equals(data)
                || DATA_LEFT_ROTATION_ID.equals(data)
                || DATA_RIGHT_ROTATION_ID.equals(data)) {
            this.solosync$transformDirty = true;
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void solosync$syncDisplayInterpolationAtTickBoundary(CallbackInfo ci) {
        boolean transformDirty = this.solosync$transformDirty;
        this.solosync$transformDirty = false;
        if (!SoloSyncConfig.get().fixDisplayEntityInterpolationSync) {
            return;
        }
        Display self = (Display) (Object) this;
        if (!self.level().isClientSide() || !this.updateRenderState || this.renderState == null) {
            return;
        }

        // 在原版覆盖 interpolationStartClientTick 与 interpolationDuration 之前，按刻边界解析旧段精确进度
        this.lastProgress = MobAnimationMath.computeDisplayExactTickBoundaryProgress(
                self.tickCount, this.interpolationStartClientTick, this.interpolationDuration
        );

        // 无论连续变换还是中途打断变向，只要收到真实矩阵变更且起始延迟为 0（未触发同值 start_interpolation 标脏），
        // 即以本刻重设起点以与 teleport_duration 严格同步，且不误继承非零陈旧延迟
        if (transformDirty && !this.updateStartTick && this.solosync$getTransformationInterpolationDelay() == 0) {
            int nextDuration = this.updateInterpolationDuration
                    ? this.solosync$getTransformationInterpolationDuration()
                    : this.interpolationDuration;
            if (nextDuration > 0) {
                this.updateStartTick = true;
            }
        }
    }
}
