/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.16.5 鱿鱼水中移动朝向平滑修复 Mixin（MC-225422）。
 */
@Mixin(Squid.class)
public abstract class SquidMixin {

    /** 判定客户端已具备有效同步速度向量的平方速率阈值 */
    private static final double SYNCED_SPEED_SQ_THRESHOLD = 1.0e-5;

    /** 判定观测位移具备有效方向信息的平方距离阈值 */
    private static final double OBSERVED_MOTION_SQ_THRESHOLD = 1.0e-6;

    @Redirect(
            method = "aiStep",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/animal/Squid;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;",
                    ordinal = 0
            )
    )
    private Vec3 solosync$useObservedMotionOnClient(Squid self) {
        Vec3 motion = self.getDeltaMovement();
        if (!self.level.isClientSide || !SoloSyncConfig.get().smoothSquidMovement) {
            return motion;
        }
        if (motion.lengthSqr() > SYNCED_SPEED_SQ_THRESHOLD) {
            return motion;
        }
        Vec3 observed = new Vec3(self.getX() - self.xo, self.getY() - self.yo, self.getZ() - self.zo);
        return observed.lengthSqr() > OBSERVED_MOTION_SQ_THRESHOLD ? observed : motion;
    }
}
