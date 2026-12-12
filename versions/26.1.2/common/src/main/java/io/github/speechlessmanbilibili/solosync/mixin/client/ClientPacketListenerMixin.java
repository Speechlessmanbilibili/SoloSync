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
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 26.1.2 客户端实体头转零刻、着陆下落方块捕获与轻点输入防双跳 Mixin。
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {

    @Shadow
    private ClientLevel level;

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
        packet.getEntityIds().forEach(entityId -> {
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
}
