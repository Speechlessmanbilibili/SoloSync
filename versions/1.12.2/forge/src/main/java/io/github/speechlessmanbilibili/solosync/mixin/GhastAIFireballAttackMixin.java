/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityGhast;
import net.minecraft.entity.projectile.EntityLargeFireball;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.12.2 恶魂火球嘴部生成位置修正 Mixin。
 */
@Mixin(targets = "net.minecraft.entity.monster.EntityGhast$AIFireballAttack")
public abstract class GhastAIFireballAttackMixin {

    /** 防止零距离归一化产生 NaN 的最小目标距离阈值 */
    private static final double MIN_DIRECTION_DISTANCE = 1.0e-4;

    /** 原版恶魂火球单位方向加速度系数 */
    private static final double FIREBALL_ACCELERATION_SCALE = 0.1;

    @Shadow
    @Final
    private EntityGhast parentEntity;

    @Redirect(
            method = "updateTask",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/World;spawnEntity(Lnet/minecraft/entity/Entity;)Z"
            )
    )
    private boolean solosync$spawnFireballAtMouth(World world, Entity entity) {
        if (SoloSyncConfig.get().ghastFireballMouthSpawn && entity instanceof EntityLargeFireball) {
            EntityLargeFireball fireball = (EntityLargeFireball) entity;
            Vec3d view = this.parentEntity.getLook(1.0F);
            double[] offset = MobAnimationMath.computeGhastMouthFireballOffset(
                    view.x, view.y, view.z, this.parentEntity.height
            );
            double spawnX = this.parentEntity.posX + offset[0];
            double spawnY = this.parentEntity.posY + offset[1];
            double spawnZ = this.parentEntity.posZ + offset[2];
            fireball.setPosition(spawnX, spawnY, spawnZ);
            fireball.prevPosX = spawnX;
            fireball.prevPosY = spawnY;
            fireball.prevPosZ = spawnZ;
            fireball.lastTickPosX = spawnX;
            fireball.lastTickPosY = spawnY;
            fireball.lastTickPosZ = spawnZ;

            EntityLivingBase target = this.parentEntity.getAttackTarget();
            if (target != null) {
                double dx = target.posX - spawnX;
                double dy = (target.getEntityBoundingBox().minY + (double) (target.height / 2.0F)) - spawnY;
                double dz = target.posZ - spawnZ;
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (dist > MIN_DIRECTION_DISTANCE) {
                    // 同步重算火球飞行加速度向量，使嘴部生成点到目标的弹道准确命中
                    fireball.accelerationX = dx / dist * FIREBALL_ACCELERATION_SCALE;
                    fireball.accelerationY = dy / dist * FIREBALL_ACCELERATION_SCALE;
                    fireball.accelerationZ = dz / dist * FIREBALL_ACCELERATION_SCALE;
                }
            }
        }
        return world.spawnEntity(entity);
    }
}
