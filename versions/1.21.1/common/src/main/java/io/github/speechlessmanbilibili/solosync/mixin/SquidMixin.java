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
 * 1.21.1 鱿鱼与发光鱿鱼水中移动朝向平滑修复 Mixin（MC-225422）。
 * 原版客户端鱿鱼不会同步 deltaMovement，导致客户端计算游动体态倾角时恒读入零向量并周期性拉扯抖动。
 * 本 Mixin 在客户端速度为零时改用上一刻到当前刻的实际位移向量推算游动姿态。
 */
@Mixin(Squid.class)
public abstract class SquidMixin {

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
        if (!self.level().isClientSide || !SoloSyncConfig.get().smoothSquidMovement) {
            return motion;
        }
        if (motion.lengthSqr() > 1.0e-5) {
            return motion;
        }
        Vec3 observed = new Vec3(self.getX() - self.xo, self.getY() - self.yo, self.getZ() - self.zo);
        return observed.lengthSqr() > 1.0e-6 ? observed : motion;
    }
}
