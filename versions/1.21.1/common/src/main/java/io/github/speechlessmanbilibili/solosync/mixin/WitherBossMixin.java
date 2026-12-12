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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 凋灵远距追击左右摇晃修复与副头旋转历史暴露 Mixin（MC-272049）。
 * 单人、局域网与多人服务端安装本模组时均自动生效。
 */
@Mixin(WitherBoss.class)
public abstract class WitherBossMixin implements WitherHeadRotationAccessor {

    /** 凋灵主身每刻平滑转向主目标的最大角速度（度） */
    private static final float WITHER_MAX_YAW_TURN_PER_TICK = 10.0f;

    @Shadow
    @Final
    private float[] yRotOHeads;

    @Shadow
    @Final
    private float[] xRotOHeads;

    @Shadow
    public abstract int getAlternativeTarget(int headIndex);

    @Override
    public float solosync$getPrevHeadYRot(int headIndex) {
        return (headIndex >= 0 && headIndex < this.yRotOHeads.length) ? this.yRotOHeads[headIndex] : 0.0f;
    }

    @Override
    public float solosync$getPrevHeadXRot(int headIndex) {
        return (headIndex >= 0 && headIndex < this.xRotOHeads.length) ? this.xRotOHeads[headIndex] : 0.0f;
    }

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void solosync$stabilizeFarTargetYaw(CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixWitherFarTargetYawJitter) {
            return;
        }
        WitherBoss self = (WitherBoss) (Object) this;
        if (self.level().isClientSide) {
            return;
        }
        int primaryTargetId = this.getAlternativeTarget(0);
        if (primaryTargetId <= 0) {
            return;
        }
        Entity target = self.level().getEntity(primaryTargetId);
        if (target == null || !target.isAlive()) {
            return;
        }
        double dx = target.getX() - self.getX();
        double dz = target.getZ() - self.getZ();
        float stabilized = MobAnimationMath.computeStabilizedWitherYaw(
                self.getYRot(), dx, dz, WITHER_MAX_YAW_TURN_PER_TICK
        );
        self.setYRot(stabilized);
        self.yHeadRot = stabilized;
    }
}
