/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAIAttackRangedBow;
import net.minecraft.entity.monster.EntityMob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.12.2 骷髅等弓手生物侧移瞄准防头部抽搐 Mixin（MC-121706）。
 */
@Mixin(EntityAIAttackRangedBow.class)
public abstract class EntityAIAttackRangedBowMixin {

    @Redirect(
            method = "updateTask",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/monster/EntityMob;faceEntity(Lnet/minecraft/entity/Entity;FF)V"
            )
    )
    private void solosync$syncLookHelperWhileStrafing(EntityMob mob, Entity target,
                                                      float maxYawIncrease, float maxPitchIncrease) {
        mob.faceEntity(target, maxYawIncrease, maxPitchIncrease);
        if (SoloSyncConfig.get().fixSkeletonStrafingLookJitter && target != null) {
            mob.getLookHelper().setLookPositionWithEntity(target, maxYawIncrease, maxPitchIncrease);
        }
    }
}
