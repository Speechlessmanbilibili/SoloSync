/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.21.1 NeoForge 骷髅等弓手生物侧移瞄准防头部抽搐 Mixin（MC-121706）。
 * NeoForge 补丁将 RangedBowAttackGoal 泛型上界从 Monster 放宽为 Mob，故此处严格拦截 Mob#lookAt 并在侧移分支同步刷新 LookControl 目标。
 */
@Mixin(RangedBowAttackGoal.class)
public abstract class RangedBowAttackGoalMixin {

    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Mob;lookAt(Lnet/minecraft/world/entity/Entity;FF)V"
            )
    )
    private void solosync$syncLookControlWhileStrafing(Mob mob, Entity target,
                                                       float maxYRotIncrease, float maxXRotIncrease) {
        mob.lookAt(target, maxYRotIncrease, maxXRotIncrease);
        if (SoloSyncConfig.get().fixSkeletonStrafingLookJitter && target != null) {
            mob.getLookControl().setLookAt(target, maxYRotIncrease, maxXRotIncrease);
        }
    }
}
