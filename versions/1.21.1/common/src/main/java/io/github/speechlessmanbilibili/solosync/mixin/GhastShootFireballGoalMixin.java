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
 * 恶魂火球嘴部生成位置修正 Mixin。
 * 修正原版火球在恶魂额头前方 4 格凭空出现的问题，改为从恶魂嘴部前方准确生成。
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
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.ghastFireballMouthSpawn) {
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

        // 依据新的嘴部出生点重新校准初速度方向指向目标，确保不因坐标修正射偏
        LivingEntity target = this.ghast.getTarget();
        if (target != null) {
            Vec3 currentDelta = fireball.getDeltaMovement();
            double speed = currentDelta.length();
            if (speed > 1.0e-4) {
                Vec3 aim = new Vec3(
                        target.getX() - spawnX,
                        target.getY(0.5) - spawnY,
                        target.getZ() - spawnZ
                );
                if (aim.lengthSqr() > 1.0e-4) {
                    fireball.setDeltaMovement(aim.normalize().scale(speed));
                }
            }
        }
    }
}
