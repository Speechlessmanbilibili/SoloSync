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
 * 1.20.1 恶魂火球嘴部生成位置修正 Mixin。
 */
@Mixin(targets = "net.minecraft.world.entity.monster.Ghast$GhastShootFireballGoal")
public abstract class GhastShootFireballGoalMixin {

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
            if (dist > 1.0e-4) {
                // 1.20.1 的 LargeFireball 使用 xPower、yPower 与 zPower 驱动飞行加速度，同步校准方向向量
                fireball.xPower = dx / dist * 0.1;
                fireball.yPower = dy / dist * 0.1;
                fireball.zPower = dz / dist * 0.1;
            }
        }
    }
}
