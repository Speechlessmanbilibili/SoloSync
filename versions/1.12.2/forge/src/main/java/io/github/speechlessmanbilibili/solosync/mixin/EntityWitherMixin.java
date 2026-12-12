/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.WitherHeadRotationAccessor;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.EntityWither;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 凋灵远距追击左右摇晃修复与副头历史旋转角暴露 Mixin（MC-272049）。
 */
@Mixin(EntityWither.class)
public abstract class EntityWitherMixin implements WitherHeadRotationAccessor {

    /** 凋灵远距追击时主身每刻允许的最大偏航转向角速度（度） */
    private static final float WITHER_MAX_YAW_TURN_PER_TICK = 10.0f;

    @Shadow
    @Final
    private float[] yRotOHeads;

    @Shadow
    @Final
    private float[] xRotOHeads;

    @Shadow
    public abstract int getWatchedTargetId(int head);

    @Override
    public float solosync$getPrevHeadYRot(int headIndex) {
        return (headIndex >= 0 && headIndex < this.yRotOHeads.length) ? this.yRotOHeads[headIndex] : 0.0f;
    }

    @Override
    public float solosync$getPrevHeadXRot(int headIndex) {
        return (headIndex >= 0 && headIndex < this.xRotOHeads.length) ? this.xRotOHeads[headIndex] : 0.0f;
    }

    @Inject(method = "onLivingUpdate", at = @At("TAIL"))
    private void solosync$stabilizeFarTargetYaw(CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixWitherFarTargetYawJitter) {
            return;
        }
        EntityWither self = (EntityWither) (Object) this;
        if (self.world == null || self.world.isRemote) {
            return;
        }
        int primaryTargetId = this.getWatchedTargetId(0);
        if (primaryTargetId <= 0) {
            return;
        }
        Entity target = self.world.getEntityByID(primaryTargetId);
        if (target == null || !target.isEntityAlive()) {
            return;
        }
        double dx = target.posX - self.posX;
        double dz = target.posZ - self.posZ;
        float stabilized = MobAnimationMath.computeStabilizedWitherYaw(
                self.rotationYaw, dx, dz, WITHER_MAX_YAW_TURN_PER_TICK
        );
        self.rotationYaw = stabilized;
        self.rotationYawHead = stabilized;
    }
}
