/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.item.ArmorStandEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Forge 客户端实体生成首刻历史坐标与朝向对齐 Mixin。
 */
@Mixin(ClientWorld.class)
public abstract class ClientLevelSpawnMixin {

    @Inject(method = "putNonPlayerEntity", at = @At("HEAD"))
    private void solosync$alignSpawnOldState(int entityId, Entity entity, CallbackInfo ci) {
        if (entity == null) {
            return;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (cfg.fixArmorStandSpawnRotation && entity instanceof ArmorStandEntity) {
            ArmorStandEntity armorStand = (ArmorStandEntity) entity;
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
