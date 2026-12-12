/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.HeadYawLerpAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.network.play.server.SPacketDestroyEntities;
import net.minecraft.network.play.server.SPacketEntityMetadata;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 1.12.2 客户端数据包同步、下落方块捕获与轻点输入防双跳 Mixin。
 */
@Mixin(NetHandlerPlayClient.class)
public abstract class NetHandlerPlayClientMixin {

    /** 超过该平方距离（32 格）视为长距离传送，直接刷新历史坐标避免画面拉影 */
    private static final double TELEPORT_SNAP_DISTANCE_SQ = 32.0 * 32.0;

    @Shadow
    private WorldClient world;

    @Redirect(
            method = "handleEntityMovement",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;setPositionAndRotationDirect(DDDFFIZ)V"
            )
    )
    private void solosync$applyZeroTickMove(Entity entity, double x, double y, double z,
                                            float yaw, float pitch, int steps, boolean teleport) {
        this.solosync$dispatchEntityLerp(entity, x, y, z, yaw, pitch, steps, teleport);
    }

    @Redirect(
            method = "handleEntityTeleport",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;setPositionAndRotationDirect(DDDFFIZ)V"
            )
    )
    private void solosync$applyZeroTickTeleport(Entity entity, double x, double y, double z,
                                                float yaw, float pitch, int steps, boolean teleport) {
        this.solosync$dispatchEntityLerp(entity, x, y, z, yaw, pitch, steps, teleport);
    }

    @Redirect(
            method = "handleEntityHeadLook",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;setRotationYawHead(F)V"
            )
    )
    private void solosync$lerpEntityHeadYaw(Entity entity, float yaw) {
        if (SoloSyncConfig.get().fix112GuiEnchantmentAndHeadLerp
                && entity instanceof EntityLivingBase
                && entity instanceof HeadYawLerpAccessor
                && !(entity instanceof EntityPlayerSP)) {
            int resolvedSteps = SoloSyncClientRuntime.resolveClientHeadLerpSteps(entity, 3);
            // 即使近处 LOD 解析为 1 步，也必须走延迟 1 刻步进路径，避免在 onEntityUpdate() 之前覆写 rotationYawHead 抹掉局部刻插值
            ((HeadYawLerpAccessor) entity).solosync$lerpHeadTo(yaw, Math.max(1, resolvedSteps));
            return;
        }
        entity.setRotationYawHead(yaw);
    }

    @Inject(
            method = "handleDestroyEntities",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/play/server/SPacketDestroyEntities;getEntityIDs()[I",
                    ordinal = 0,
                    shift = At.Shift.BEFORE
            )
    )
    private void solosync$captureRemovingFallingBlocks(SPacketDestroyEntities packetIn, CallbackInfo ci) {
        if (!SoloSyncConfig.get().smoothFallingBlockLanding || this.world == null) {
            return;
        }
        int[] ids = packetIn.getEntityIDs();
        for (int entityId : ids) {
            Entity entity = this.world.getEntityByID(entityId);
            if (entity != null) {
                SoloSyncClientRuntime.onClientEntityRemoving(this.world, entity);
            }
        }
    }

    @Redirect(
            method = "handleEntityMetadata",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/datasync/EntityDataManager;setEntryValues(Ljava/util/List;)V"
            )
    )
    private void solosync$protectLocalPlayerInputPose(EntityDataManager dataManager,
                                                      List<EntityDataManager.DataEntry<?>> entries,
                                                      SPacketEntityMetadata packetIn) {
        if (!SoloSyncConfig.get().fixRapidInputPoseDoubleBounce || this.world == null) {
            dataManager.setEntryValues(entries);
            return;
        }
        Entity entity = this.world.getEntityByID(packetIn.getEntityId());
        if (!(entity instanceof EntityPlayerSP)) {
            dataManager.setEntryValues(entries);
            return;
        }
        EntityPlayerSP localPlayer = (EntityPlayerSP) entity;
        List<EntityDataManager.DataEntry<?>> filtered =
                SoloSyncClientRuntime.filterLocalPlayerEntityData(localPlayer, entries);
        dataManager.setEntryValues(filtered);
    }

    @Unique
    private void solosync$dispatchEntityLerp(Entity entity, double x, double y, double z,
                                             float yaw, float pitch, int steps, boolean teleport) {
        if (!SoloSyncClientRuntime.isZeroTickSyncActive() || entity instanceof EntityPlayerSP) {
            entity.setPositionAndRotationDirect(x, y, z, yaw, pitch, steps, teleport);
            return;
        }
        double dx = x - entity.posX;
        double dy = y - entity.posY;
        double dz = z - entity.posZ;
        if (dx * dx + dy * dy + dz * dz > TELEPORT_SNAP_DISTANCE_SQ) {
            entity.prevPosX = x;
            entity.prevPosY = y;
            entity.prevPosZ = z;
            entity.lastTickPosX = x;
            entity.lastTickPosY = y;
            entity.lastTickPosZ = z;
            entity.setPositionAndRotationDirect(x, y, z, yaw, pitch, 1, teleport);
            return;
        }
        int resolvedSteps = SoloSyncClientRuntime.resolveClientLerpSteps(entity, steps, yaw);
        entity.setPositionAndRotationDirect(x, y, z, yaw, pitch, resolvedSteps, teleport);
    }
}
