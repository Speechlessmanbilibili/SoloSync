/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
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

import java.util.function.BooleanSupplier;

/**
 * 26.1.2 恶魂与快乐恶魂飞行平滑加速 Mixin（MC-185626）。
 * 将原版每隔 2～6 刻施加的单次脉冲推力均摊至本周期每一刻连续施加，
 * 严格保持总冲量、稳态均速、碰撞判定频率与停驻逻辑与原版一致。
 */
@Mixin(Ghast.GhastMoveControl.class)
public abstract class GhastMoveControlMixin extends MoveControl {

    @Shadow
    @Final
    private Mob ghast;

    @Shadow
    private int floatDuration;

    @Shadow
    @Final
    private BooleanSupplier shouldBeStopped;

    @Shadow
    protected abstract boolean canReach(Vec3 delta);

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

        if (this.shouldBeStopped.getAsBoolean()) {
            this.operation = MoveControl.Operation.WAIT;
            this.ghast.stopInPlace();
            this.solosync$impulseTicksRemaining = 0;
            this.solosync$hasLastWanted = false;
        }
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
            if (this.canReach(delta)) {
                double totalImpulse = this.ghast.getAttributeValue(Attributes.FLYING_SPEED) * 5.0D / 3.0D;
                double perTickImpulse = MobAnimationMath.computeSmoothGhastPerTickImpulse(totalImpulse, cycleTicks);
                Vec3 dir = delta.normalize();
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
