/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 26.1.2 船只乘客第三人称头部惯性恢复 Mixin（MC-122731 与 MC-258579）。
 */
@Mixin(AbstractBoat.class)
public abstract class AbstractBoatMixin {

    @Redirect(
            method = "clampRotation",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;setYHeadRot(F)V"
            )
    )
    private void solosync$preservePlayerHeadInertia(Entity passenger, float clampedYaw) {
        // 玩家在 LivingEntity.aiStep 中自带平滑转头惯性，跳过船只强制覆写头部朝向即可恢复第三人称柔和转头（MC-258579）
        if (SoloSyncConfig.get().fixRidingCameraLagAndBoatJitter && passenger instanceof Player) {
            return;
        }
        passenger.setYHeadRot(clampedYaw);
    }
}
