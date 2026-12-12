/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 1.20.1 客户端数据包同步、下落方块捕获与轻点输入防双跳 Mixin。
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {

    /** 超过该平方距离（32 格）视为长距离传送，直接刷新历史坐标避免画面拉影 */
    private static final double TELEPORT_SNAP_DISTANCE_SQ = 32.0 * 32.0;

    /** 纯旋转包复用同步基准坐标的安全距离阈值平方（16 格），防范未同步基准的第三方模组实体 */
    private static final double ROTATION_PACKET_BASE_GUARD_SQ = 16.0 * 16.0;

    @Shadow
    private ClientLevel level;

    @Redirect(
            method = "handleMoveEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;lerpTo(DDDFFIZ)V"
            )
    )
    private void solosync$applyZeroTickMove(Entity entity, double x, double y, double z,
                                            float yRot, float xRot, int steps, boolean teleport,
                                            ClientboundMoveEntityPacket packet) {
        double targetX = x;
        double targetY = y;
        double targetZ = z;
        // 修复 MC-255263：纯旋转包原版误把当前插值半途坐标传入 lerpTo 导致位移插值被截断，改用最新同步位置基准
        if (!packet.hasPosition() && packet.hasRotation()
                && SoloSyncConfig.get().fixRotationPacketBreaksLerp
                && !(entity instanceof LocalPlayer)) {
            Vec3 syncedBase = entity.getPositionCodec().decode(0L, 0L, 0L);
            if (syncedBase.distanceToSqr(x, y, z) <= ROTATION_PACKET_BASE_GUARD_SQ) {
                targetX = syncedBase.x;
                targetY = syncedBase.y;
                targetZ = syncedBase.z;
            }
        }
        this.solosync$dispatchEntityLerp(entity, targetX, targetY, targetZ, yRot, xRot, steps, teleport);
    }

    @Redirect(
            method = "handleTeleportEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;lerpTo(DDDFFIZ)V"
            )
    )
    private void solosync$applyZeroTickTeleport(Entity entity, double x, double y, double z,
                                                float yRot, float xRot, int steps, boolean teleport) {
        this.solosync$dispatchEntityLerp(entity, x, y, z, yRot, xRot, steps, teleport);
    }

    @Redirect(
            method = "handleRotateMob",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;lerpHeadTo(FI)V"
            )
    )
    private void solosync$applyZeroTickHeadRotate(Entity entity, float yHeadRot, int steps) {
        if (SoloSyncClientRuntime.isZeroTickSyncActive() && !(entity instanceof LocalPlayer)) {
            int resolved = SoloSyncClientRuntime.resolveClientHeadLerpSteps(entity, steps);
            entity.lerpHeadTo(yHeadRot, resolved);
            return;
        }
        entity.lerpHeadTo(yHeadRot, steps);
    }

    @Inject(
            method = "handleRemoveEntities",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/game/ClientboundRemoveEntitiesPacket;getEntityIds()Lit/unimi/dsi/fastutil/ints/IntList;",
                    shift = At.Shift.BEFORE
            )
    )
    private void solosync$captureRemovingFallingBlocks(ClientboundRemoveEntitiesPacket packet, CallbackInfo ci) {
        if (!SoloSyncConfig.get().smoothFallingBlockLanding || this.level == null) {
            return;
        }
        packet.getEntityIds().forEach((int entityId) -> {
            Entity entity = this.level.getEntity(entityId);
            if (entity != null) {
                SoloSyncClientRuntime.onClientEntityRemoving(this.level, entity);
            }
        });
    }

    @Redirect(
            method = "handleSetEntityData",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/syncher/SynchedEntityData;assignValues(Ljava/util/List;)V"
            )
    )
    private void solosync$protectLocalPlayerInputPose(SynchedEntityData data,
                                                      List<SynchedEntityData.DataValue<?>> values,
                                                      ClientboundSetEntityDataPacket packet) {
        if (!SoloSyncConfig.get().fixRapidInputPoseDoubleBounce || this.level == null) {
            data.assignValues(values);
            return;
        }
        Entity entity = this.level.getEntity(packet.id());
        if (!(entity instanceof LocalPlayer localPlayer)) {
            data.assignValues(values);
            return;
        }
        // 在写入 SynchedEntityData 前预先过滤滞后回传的个人输入位，避免先污染再回写（MC-248973 与 MC-159163）
        List<SynchedEntityData.DataValue<?>> filtered = SoloSyncClientRuntime.filterLocalPlayerEntityData(localPlayer, values);
        data.assignValues(filtered);
    }

    @Unique
    private void solosync$dispatchEntityLerp(Entity entity, double x, double y, double z,
                                             float yRot, float xRot, int steps, boolean teleport) {
        if (!SoloSyncClientRuntime.isZeroTickSyncActive() || entity instanceof LocalPlayer) {
            entity.lerpTo(x, y, z, yRot, xRot, steps, teleport);
            return;
        }
        // 大距离传送直接对齐旧坐标防止跨区拉影，常规移动保持真实服务端目标角并按转角幅度选择 1 或 2 步
        double dx = x - entity.getX();
        double dy = y - entity.getY();
        double dz = z - entity.getZ();
        if (dx * dx + dy * dy + dz * dz > TELEPORT_SNAP_DISTANCE_SQ) {
            entity.xo = x;
            entity.yo = y;
            entity.zo = z;
            entity.xOld = x;
            entity.yOld = y;
            entity.zOld = z;
            entity.lerpTo(x, y, z, yRot, xRot, 1, teleport);
            return;
        }
        int resolvedSteps = SoloSyncClientRuntime.resolveClientLerpSteps(entity, steps, yRot);
        entity.lerpTo(x, y, z, yRot, xRot, resolvedSteps, teleport);
    }
}
