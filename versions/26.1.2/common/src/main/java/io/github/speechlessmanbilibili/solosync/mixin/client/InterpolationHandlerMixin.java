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
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1.2 统一实体插值器优化 Mixin。
 * <ul>
 *   <li>仅作用于客户端非本地玩家实体，并缓存原版初始步数以便关闭配置或切入多人后完整复原。</li>
 *   <li>单人零刻同步下保留真实服务端目标角，常规移动 1 步到位，仅大角度跳变平滑采用 2 步。</li>
 *   <li>矿车与船在多人模式下也移除原版额外增加的插值滞后。</li>
 * </ul>
 */
@Mixin(InterpolationHandler.class)
public abstract class InterpolationHandlerMixin {

    @Shadow
    @Final
    private Entity entity;

    @Shadow
    private int interpolationSteps;

    /** 缓存实体原始插值步数，-1 表示尚未记录 */
    @Unique
    private int solosync$originalSteps = -1;

    @Inject(method = "setInterpolationLength", at = @At("TAIL"))
    private void solosync$trackCustomInterpolationLength(int steps, CallbackInfo ci) {
        this.solosync$originalSteps = steps;
    }

    @Inject(method = "interpolateTo", at = @At("HEAD"))
    private void solosync$tuneInterpolationLength(Vec3 position, float yRot, float xRot, CallbackInfo ci) {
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
                && baseSteps > InterpolationHandler.DEFAULT_INTERPOLATION_STEPS) {
            baseSteps = InterpolationHandler.DEFAULT_INTERPOLATION_STEPS;
        }
        if (SoloSyncClientRuntime.isZeroTickSyncActive()) {
            this.interpolationSteps = SoloSyncClientRuntime.resolveClientLerpSteps(this.entity, baseSteps, yRot);
            return;
        }
        this.interpolationSteps = baseSteps;
    }
}
