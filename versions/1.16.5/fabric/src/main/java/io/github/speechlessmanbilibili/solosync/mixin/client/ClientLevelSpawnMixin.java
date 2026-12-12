/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 客户端实体生成首刻历史坐标与朝向对齐 Mixin，消除弹射物与掉落物出生瞬间从原点闪回拉影。
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelSpawnMixin {

    @Inject(method = "putNonPlayerEntity", at = @At("HEAD"))
    private void solosync$alignSpawnOldState(int entityId, Entity entity, CallbackInfo ci) {
        if (entity == null) {
            return;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (cfg.fixArmorStandSpawnRotation && entity instanceof ArmorStand) {
            ArmorStand armorStand = (ArmorStand) entity;
            float standYaw = armorStand.yRot;
            armorStand.yBodyRot = standYaw;
            armorStand.yBodyRotO = standYaw;
            armorStand.yHeadRot = standYaw;
            armorStand.yHeadRotO = standYaw;
        }
        if (!cfg.fixEntitySpawnPhase) {
            return;
        }
        double x = entity.getX();
        double y = entity.getY();
        double z = entity.getZ();
        entity.xo = x;
        entity.yo = y;
        entity.zo = z;
        entity.xOld = x;
        entity.yOld = y;
        entity.zOld = z;
        entity.yRotO = entity.yRot;
        entity.xRotO = entity.xRot;
        if (entity instanceof LivingEntity) {
            LivingEntity living = (LivingEntity) entity;
            living.yBodyRotO = living.yBodyRot;
            living.yHeadRotO = living.yHeadRot;
        }
    }
}
