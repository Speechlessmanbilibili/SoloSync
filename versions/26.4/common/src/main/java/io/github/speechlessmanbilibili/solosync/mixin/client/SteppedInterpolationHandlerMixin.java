/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.AbstractInterpolationHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.entity.SteppedInterpolationHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.4 分段步进插值器单人零刻同步适配 Mixin。
 * 26.4 原版已重写 SteppedInterpolationHandler 并原生修复 MC-311974 与 MC-311976，
 * 此处仅在单人近距每刻同步启用时简化路径并动态调节插值窗口步数。
 */
@Mixin(SteppedInterpolationHandler.class)
public abstract class SteppedInterpolationHandlerMixin extends AbstractInterpolationHandler {

    /** 缓存实体原始插值步数，-1 表示尚未记录 */
    @Unique
    private int solosync$originalSteps = -1;

    protected SteppedInterpolationHandlerMixin(Entity entity, int interpolationSteps) {
        super(entity, interpolationSteps);
    }

    @ModifyVariable(method = "startInterpolating", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private PositionPath solosync$simplifyPathOnZeroTick(PositionPath path) {
        if (!this.entity.level().isClientSide()
                || !SoloSyncClientRuntime.isEntityInNearSyncLod(this.entity)) {
            return path;
        }
        // 保留 26.4 原版 startImmediately 立即切入语义，再简化为直达最新终点的单段路径
        if (path instanceof PositionPath.Stepped stepped && stepped.startImmediately()) {
            this.cancel();
        }
        return PositionPath.of(path.endPosition());
    }

    @Inject(method = "startInterpolating", at = @At("HEAD"))
    private void solosync$tuneSteppedWindow(PositionPath position, float yRot, float xRot, CallbackInfo ci) {
        if (!this.entity.level().isClientSide() || this.entity instanceof LocalPlayer) {
            return;
        }
        if (this.solosync$originalSteps < 0) {
            this.solosync$originalSteps = this.interpolationSteps;
        }
        if (this.solosync$originalSteps == 0) {
            return;
        }
        if (SoloSyncClientRuntime.isZeroTickSyncActive()) {
            this.interpolationSteps = SoloSyncClientRuntime.resolveClientLerpSteps(
                    this.entity, this.solosync$originalSteps, yRot
            );
            return;
        }
        this.interpolationSteps = this.solosync$originalSteps;
    }
}
