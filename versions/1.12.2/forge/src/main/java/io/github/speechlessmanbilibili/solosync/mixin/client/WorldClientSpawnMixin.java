/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 客户端实体生成首刻历史坐标对齐与区块卸载清理 Mixin。
 */
@Mixin(WorldClient.class)
public abstract class WorldClientSpawnMixin {

    @Inject(method = "addEntityToWorld", at = @At("HEAD"))
    private void solosync$alignSpawnOldState(int entityID, Entity entityToSpawn, CallbackInfo ci) {
        if (entityToSpawn == null) {
            return;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (cfg.fixArmorStandSpawnRotation && entityToSpawn instanceof EntityArmorStand) {
            EntityArmorStand armorStand = (EntityArmorStand) entityToSpawn;
            float standYaw = armorStand.rotationYaw;
            armorStand.renderYawOffset = standYaw;
            armorStand.prevRenderYawOffset = standYaw;
            armorStand.rotationYawHead = standYaw;
            armorStand.prevRotationYawHead = standYaw;
        }
        if (!cfg.fixEntitySpawnPhase) {
            return;
        }
        entityToSpawn.prevPosX = entityToSpawn.posX;
        entityToSpawn.prevPosY = entityToSpawn.posY;
        entityToSpawn.prevPosZ = entityToSpawn.posZ;
        entityToSpawn.lastTickPosX = entityToSpawn.posX;
        entityToSpawn.lastTickPosY = entityToSpawn.posY;
        entityToSpawn.lastTickPosZ = entityToSpawn.posZ;
        entityToSpawn.prevRotationYaw = entityToSpawn.rotationYaw;
        entityToSpawn.prevRotationPitch = entityToSpawn.rotationPitch;
        if (entityToSpawn instanceof EntityLivingBase) {
            EntityLivingBase living = (EntityLivingBase) entityToSpawn;
            living.prevRenderYawOffset = living.renderYawOffset;
            living.prevRotationYawHead = living.rotationYawHead;
        }
    }

    @Inject(method = "doPreChunk", at = @At("TAIL"))
    private void solosync$onChunkUnloaded(int chunkX, int chunkZ, boolean loadChunk, CallbackInfo ci) {
        if (!loadChunk) {
            SoloSyncClientRuntime.onClientChunkUnloaded((WorldClient) (Object) this, chunkX, chunkZ);
        }
    }
}
