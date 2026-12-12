/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.monster.Monster;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 26.1.2 Fabric 骷髅等弓手生物侧移瞄准防头部抽搐 Mixin（MC-121706）。
 * 在侧移分支调用 Monster#lookAt 后同步刷新 LookControl 目标，避免下一刻视线控制器将俯仰强行归零。
 */
@Mixin(RangedBowAttackGoal.class)
public abstract class RangedBowAttackGoalMixin {

    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/monster/Monster;lookAt(Lnet/minecraft/world/entity/Entity;FF)V"
            )
    )
    private void solosync$syncLookControlWhileStrafing(Monster mob, Entity target,
                                                       float maxYRotIncrease, float maxXRotIncrease) {
        mob.lookAt(target, maxYRotIncrease, maxXRotIncrease);
        if (SoloSyncConfig.get().fixSkeletonStrafingLookJitter && target != null) {
            mob.getLookControl().setLookAt(target, maxYRotIncrease, maxXRotIncrease);
        }
    }
}
