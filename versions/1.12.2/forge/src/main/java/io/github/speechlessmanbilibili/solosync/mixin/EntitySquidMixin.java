/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.passive.EntitySquid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 鱿鱼水中移动朝向平滑修复 Mixin（MC-225422）。
 * 客户端未同步鱿鱼速度向量时，利用相邻刻真实位移临时驱动 squidYaw 与 squidPitch 计算，并在方法返回前还原原速度字段。
 */
@Mixin(EntitySquid.class)
public abstract class EntitySquidMixin {

    /** 判定客户端已具备有效同步速度向量的平方速率阈值 */
    private static final double SYNCED_SPEED_SQ_THRESHOLD = 1.0e-5;

    /** 判定观测位移具备有效方向信息的平方距离阈值 */
    private static final double OBSERVED_MOTION_SQ_THRESHOLD = 1.0e-6;

    @Unique
    private boolean solosync$patchedMotion;

    @Unique
    private double solosync$savedMotionX;

    @Unique
    private double solosync$savedMotionY;

    @Unique
    private double solosync$savedMotionZ;

    @Inject(
            method = "onLivingUpdate",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/passive/EntityWaterMob;onLivingUpdate()V",
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$feedObservedMotionOnClient(CallbackInfo ci) {
        this.solosync$patchedMotion = false;
        EntitySquid self = (EntitySquid) (Object) this;
        if (self.world == null || !self.world.isRemote || !SoloSyncConfig.get().smoothSquidMovement) {
            return;
        }
        double speedSq = self.motionX * self.motionX + self.motionY * self.motionY + self.motionZ * self.motionZ;
        if (speedSq > SYNCED_SPEED_SQ_THRESHOLD) {
            return;
        }
        double dx = self.posX - self.prevPosX;
        double dy = self.posY - self.prevPosY;
        double dz = self.posZ - self.prevPosZ;
        if (dx * dx + dy * dy + dz * dz > OBSERVED_MOTION_SQ_THRESHOLD) {
            this.solosync$savedMotionX = self.motionX;
            this.solosync$savedMotionY = self.motionY;
            this.solosync$savedMotionZ = self.motionZ;
            self.motionX = dx;
            self.motionY = dy;
            self.motionZ = dz;
            this.solosync$patchedMotion = true;
        }
    }

    @Inject(method = "onLivingUpdate", at = @At("RETURN"))
    private void solosync$restoreMotionOnClient(CallbackInfo ci) {
        if (this.solosync$patchedMotion) {
            EntitySquid self = (EntitySquid) (Object) this;
            self.motionX = this.solosync$savedMotionX;
            self.motionY = this.solosync$savedMotionY;
            self.motionZ = this.solosync$savedMotionZ;
            this.solosync$patchedMotion = false;
        }
    }
}
