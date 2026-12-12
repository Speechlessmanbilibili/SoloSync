/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.entity.monster.MonsterEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.16.5 Forge 骷髅等弓手生物侧移瞄准防头部抽搐 Mixin（MC-121706）。
 */
@Mixin(RangedBowAttackGoal.class)
public abstract class RangedBowAttackGoalMixin {

    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/monster/MonsterEntity;lookAt(Lnet/minecraft/entity/Entity;FF)V"
            )
    )
    private void solosync$syncLookControlWhileStrafing(MonsterEntity mob, Entity target,
                                                       float maxYRotIncrease, float maxXRotIncrease) {
        mob.lookAt(target, maxYRotIncrease, maxXRotIncrease);
        if (SoloSyncConfig.get().fixSkeletonStrafingLookJitter && target != null) {
            mob.getLookControl().setLookAt(target, maxYRotIncrease, maxXRotIncrease);
        }
    }
}
