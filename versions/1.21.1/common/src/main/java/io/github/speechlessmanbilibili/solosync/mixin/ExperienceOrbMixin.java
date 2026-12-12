/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.21.1 经验球客户端平滑插值（MC-278249）与熔岩弹跳双端确定性同步修复（MC-302022）Mixin。
 * 配合服务端更高频的位置同步，在客户端为经验球提供平滑插值而非硬瞬移，同时将熔岩弹跳改为双端确定性随机器并置位 hasImpulse。
 */
@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbMixin extends Entity {

    /** 超过该平方距离（32 格）视为跨区传送，直接瞬移对齐避免拉出残影 */
    private static final double TELEPORT_SNAP_DISTANCE_SQ = 32.0 * 32.0;

    /** 客户端经验球插值最大步数上限 */
    private static final int MAX_ORB_LERP_STEPS = 3;

    @Unique
    private double solosync$lerpX;

    @Unique
    private double solosync$lerpY;

    @Unique
    private double solosync$lerpZ;

    @Unique
    private int solosync$lerpSteps;

    protected ExperienceOrbMixin(EntityType<?> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (!SoloSyncConfig.get().fixExperienceOrbJitter || !this.level().isClientSide) {
            super.lerpTo(x, y, z, yRot, xRot, steps);
            return;
        }
        double dx = x - this.getX();
        double dy = y - this.getY();
        double dz = z - this.getZ();
        if (dx * dx + dy * dy + dz * dz > TELEPORT_SNAP_DISTANCE_SQ) {
            this.solosync$lerpSteps = 0;
            this.setPos(x, y, z);
            this.xo = x;
            this.yo = y;
            this.zo = z;
            this.xOld = x;
            this.yOld = y;
            this.zOld = z;
            return;
        }
        this.solosync$lerpX = x;
        this.solosync$lerpY = y;
        this.solosync$lerpZ = z;
        this.solosync$lerpSteps = Math.max(1, Math.min(steps, MAX_ORB_LERP_STEPS));
    }

    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/ExperienceOrb;setDeltaMovement(DDD)V"
            )
    )
    private void solosync$syncLavaBounceVelocity(ExperienceOrb self, double vx, double vy, double vz) {
        if (!SoloSyncConfig.get().fixExperienceOrbLavaDesync) {
            self.setDeltaMovement(vx, vy, vz);
            return;
        }
        double[] synced = MobAnimationMath.computeSyncedLavaBounceVelocity(
                self.getUUID().getLeastSignificantBits(),
                self.level().getGameTime()
        );
        self.setDeltaMovement(synced[0], synced[1], synced[2]);
        self.hasImpulse = true;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void solosync$smoothClientOrbPosition(CallbackInfo ci) {
        if (!this.level().isClientSide || !SoloSyncConfig.get().fixExperienceOrbJitter) {
            return;
        }
        if (this.solosync$lerpSteps > 0) {
            double stepX = (this.solosync$lerpX - this.getX()) / (double) this.solosync$lerpSteps;
            double stepY = (this.solosync$lerpY - this.getY()) / (double) this.solosync$lerpSteps;
            double stepZ = (this.solosync$lerpZ - this.getZ()) / (double) this.solosync$lerpSteps;
            this.solosync$lerpSteps--;
            double newX = this.getX() + stepX;
            double newY = this.getY() + stepY;
            double newZ = this.getZ() + stepZ;
            this.setPos(newX, newY, newZ);
            // 将本地速度向量对齐至本刻实际总位移（含原版物理步进与纠偏步长），保留平滑动量而非把残差当整刻速度
            this.setDeltaMovement(new Vec3(newX - this.xo, newY - this.yo, newZ - this.zo));
        }
    }
}
