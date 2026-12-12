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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Fabric 恶魂飞行平滑加速 Mixin（MC-185626）。
 * 将原版每隔 2～6 刻施加一次的 0.1 大脉冲推力均摊至本周期每一刻连续施加，总冲量与稳态均速保持不变。
 */
@Mixin(targets = "net.minecraft.world.entity.monster.Ghast$GhastMoveControl")
public abstract class GhastMoveControlMixin extends MoveControl {

    /** 原版恶魂每次推进周期施加的总冲量幅值 */
    private static final double VANILLA_CYCLE_IMPULSE = 0.1D;

    @Shadow
    @Final
    private Ghast ghast;

    @Shadow
    private int floatDuration;

    @Shadow
    protected abstract boolean canReach(Vec3 pos, int length);

    @Unique
    private double solosync$impulseStepX;

    @Unique
    private double solosync$impulseStepY;

    @Unique
    private double solosync$impulseStepZ;

    @Unique
    private int solosync$impulseTicksRemaining;

    @Unique
    private double solosync$lastWantedX;

    @Unique
    private double solosync$lastWantedY;

    @Unique
    private double solosync$lastWantedZ;

    @Unique
    private boolean solosync$hasLastWanted;

    protected GhastMoveControlMixin(Mob mob) {
        super(mob);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void solosync$smoothGhastImpulse(CallbackInfo ci) {
        if (!SoloSyncConfig.get().smoothGhastFlightAcceleration) {
            this.solosync$impulseTicksRemaining = 0;
            this.solosync$hasLastWanted = false;
            return;
        }
        ci.cancel();

        if (this.operation != MoveControl.Operation.MOVE_TO) {
            this.solosync$impulseTicksRemaining = 0;
            this.solosync$hasLastWanted = false;
            return;
        }

        // 目标坐标变更（AI 调用 setWantedPosition）时立即清空旧方向残余推力并重检 canReach
        if (!this.solosync$hasLastWanted
                || Double.compare(this.wantedX, this.solosync$lastWantedX) != 0
                || Double.compare(this.wantedY, this.solosync$lastWantedY) != 0
                || Double.compare(this.wantedZ, this.solosync$lastWantedZ) != 0) {
            this.solosync$lastWantedX = this.wantedX;
            this.solosync$lastWantedY = this.wantedY;
            this.solosync$lastWantedZ = this.wantedZ;
            this.solosync$hasLastWanted = true;
            this.solosync$impulseTicksRemaining = 0;
            this.floatDuration = 0;
        }

        if (this.floatDuration-- <= 0) {
            int cycleTicks = this.ghast.getRandom().nextInt(5) + 2;
            this.floatDuration = cycleTicks - 1;
            Vec3 delta = new Vec3(
                    this.wantedX - this.ghast.getX(),
                    this.wantedY - this.ghast.getY(),
                    this.wantedZ - this.ghast.getZ()
            );
            double length = delta.length();
            Vec3 dir = delta.normalize();
            if (this.canReach(dir, Mth.ceil(length))) {
                double perTickImpulse = MobAnimationMath.computeSmoothGhastPerTickImpulse(VANILLA_CYCLE_IMPULSE, cycleTicks);
                this.solosync$impulseStepX = dir.x * perTickImpulse;
                this.solosync$impulseStepY = dir.y * perTickImpulse;
                this.solosync$impulseStepZ = dir.z * perTickImpulse;
                this.solosync$impulseTicksRemaining = cycleTicks;
            } else {
                this.operation = MoveControl.Operation.WAIT;
                this.solosync$impulseTicksRemaining = 0;
                this.solosync$hasLastWanted = false;
                return;
            }
        }

        if (this.solosync$impulseTicksRemaining > 0) {
            this.ghast.setDeltaMovement(this.ghast.getDeltaMovement().add(
                    this.solosync$impulseStepX, this.solosync$impulseStepY, this.solosync$impulseStepZ
            ));
            this.solosync$impulseTicksRemaining--;
        }
    }
}
