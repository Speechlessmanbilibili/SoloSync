package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 客户端实体生成首刻历史坐标与朝向对齐 Mixin，消除弹射物与掉落物出生瞬间拉影。
 */
@Mixin(WorldClient.class)
public abstract class WorldClientSpawnMixin {

    @Inject(method = "addEntityToWorld", at = @At("HEAD"))
    private void solosync$alignSpawnOldState(int entityID, Entity entityToSpawn, CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixEntitySpawnPhase || entityToSpawn == null) {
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
}
