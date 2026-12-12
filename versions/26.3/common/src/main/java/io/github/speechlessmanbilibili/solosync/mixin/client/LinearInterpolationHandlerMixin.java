/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.AbstractInterpolationHandler;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.3 线性插值器优化 Mixin（主要覆盖矿车、船只与线性插值实体）。
 * 在单人零刻同步下保留真实服务端目标角并动态选择 1 或 2 步，在多人模式下取消矿车与船多余插值滞后，
 * 并缓存原始步数以便在配置关闭或切换会话后完整复原。
 */
@Mixin(LinearInterpolationHandler.class)
public abstract class LinearInterpolationHandlerMixin extends AbstractInterpolationHandler {

    /** 缓存实体原始插值步数，-1 表示尚未记录 */
    @Unique
    private int solosync$originalSteps = -1;

    protected LinearInterpolationHandlerMixin(Entity entity, int interpolationSteps) {
        super(entity, interpolationSteps);
    }

    @Inject(method = "setInterpolationLength", at = @At("TAIL"))
    private void solosync$trackCustomInterpolationLength(int steps, CallbackInfo ci) {
        this.solosync$originalSteps = steps;
    }

    @Inject(method = "startInterpolating", at = @At("HEAD"))
    private void solosync$tuneLinearWindow(PositionPath position, float yRot, float xRot, CallbackInfo ci) {
        if (!this.entity.level().isClientSide() || this.entity instanceof LocalPlayer) {
            return;
        }
        if (this.solosync$originalSteps < 0) {
            this.solosync$originalSteps = this.interpolationSteps;
        }
        if (this.solosync$originalSteps == 0) {
            return;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        // 保护展示实体（Display）的自定义 teleport_duration，不被单人零刻同步压扁（MC-295859）
        if (cfg.fixDisplayEntityInterpolationSync && this.entity instanceof Display) {
            this.interpolationSteps = this.solosync$originalSteps;
            return;
        }
        int baseSteps = this.solosync$originalSteps;
        if (cfg.vehicleZeroExtraLerp
                && (this.entity instanceof AbstractMinecart || this.entity instanceof AbstractBoat)
                && baseSteps > LinearInterpolationHandler.DEFAULT_INTERPOLATION_STEPS) {
            baseSteps = LinearInterpolationHandler.DEFAULT_INTERPOLATION_STEPS;
        }
        if (SoloSyncClientRuntime.isZeroTickSyncActive()) {
            this.interpolationSteps = SoloSyncClientRuntime.resolveClientLerpSteps(this.entity, baseSteps, yRot);
            return;
        }
        this.interpolationSteps = baseSteps;
    }
}
