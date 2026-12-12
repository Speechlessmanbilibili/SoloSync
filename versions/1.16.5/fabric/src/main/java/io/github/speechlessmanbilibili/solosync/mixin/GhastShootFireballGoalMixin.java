/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.16.5 恶魂火球嘴部生成位置修正 Mixin。
 */
@Mixin(targets = "net.minecraft.world.entity.monster.Ghast$GhastShootFireballGoal")
public abstract class GhastShootFireballGoalMixin {

    /** 防止零距离归一化产生 NaN 的最小目标距离阈值 */
    private static final double MIN_DIRECTION_DISTANCE = 1.0e-4;

    /** 原版恶魂火球单位方向加速度系数 */
    private static final double FIREBALL_POWER_SCALE = 0.1;

    @Shadow
    @Final
    private Ghast ghast;

    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/projectile/LargeFireball;setPos(DDD)V"
            )
    )
    private void solosync$spawnFireballAtMouth(LargeFireball fireball, double origX, double origY, double origZ) {
        if (!SoloSyncConfig.get().ghastFireballMouthSpawn) {
            fireball.setPos(origX, origY, origZ);
            return;
        }
        Vec3 view = this.ghast.getViewVector(1.0F);
        double[] offset = MobAnimationMath.computeGhastMouthFireballOffset(
                view.x, view.y, view.z, this.ghast.getBbHeight()
        );
        double spawnX = this.ghast.getX() + offset[0];
        double spawnY = this.ghast.getY() + offset[1];
        double spawnZ = this.ghast.getZ() + offset[2];
        fireball.setPos(spawnX, spawnY, spawnZ);
        fireball.xo = spawnX;
        fireball.yo = spawnY;
        fireball.zo = spawnZ;

        LivingEntity target = this.ghast.getTarget();
        if (target != null) {
            double dx = target.getX() - spawnX;
            double dy = target.getY(0.5) - spawnY;
            double dz = target.getZ() - spawnZ;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > MIN_DIRECTION_DISTANCE) {
                // 同步重算火球飞行加速度向量，使嘴部生成点到目标的弹道准确命中
                fireball.xPower = dx / dist * FIREBALL_POWER_SCALE;
                fireball.yPower = dy / dist * FIREBALL_POWER_SCALE;
                fireball.zPower = dz / dist * FIREBALL_POWER_SCALE;
            }
        }
    }
}
