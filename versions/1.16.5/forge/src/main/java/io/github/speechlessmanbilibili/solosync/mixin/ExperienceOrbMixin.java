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
import net.minecraft.entity.EntityType;
import net.minecraft.entity.item.ExperienceOrbEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.16.5 Forge 经验球熔岩弹跳双端确定性同步修复 Mixin（MC-302022）。
 * 原版客户端与服务端各自使用非确定性随机源生成熔岩弹跳速度，导致双端轨迹分叉并在同步时瞬移。
 * 改用与 26.4 一致的实体 UUID 与世界刻数合种随机器计算速度，并置位 hasImpulse 及时回传。
 */
@Mixin(ExperienceOrbEntity.class)
public abstract class ExperienceOrbMixin extends Entity {

    protected ExperienceOrbMixin(EntityType<?> type, World level) {
        super(type, level);
    }

    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/item/ExperienceOrbEntity;setDeltaMovement(DDD)V"
            )
    )
    private void solosync$syncLavaBounceVelocity(ExperienceOrbEntity self, double vx, double vy, double vz) {
        if (!SoloSyncConfig.get().fixExperienceOrbLavaDesync) {
            self.setDeltaMovement(vx, vy, vz);
            return;
        }
        double[] synced = MobAnimationMath.computeSyncedLavaBounceVelocity(
                self.getUUID().getLeastSignificantBits(),
                self.level.getGameTime()
        );
        self.setDeltaMovement(synced[0], synced[1], synced[2]);
        self.hasImpulse = true;
    }
}
