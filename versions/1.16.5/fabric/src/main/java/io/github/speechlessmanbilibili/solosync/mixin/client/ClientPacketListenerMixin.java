package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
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
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 1.16.5 客户端数据包同步、下落方块捕获与轻点输入防双跳 Mixin。
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {

    /** 超过该平方距离（32 格）视为长距离传送，直接刷新历史坐标避免画面拉影 */
    private static final double TELEPORT_SNAP_DISTANCE_SQ = 32.0 * 32.0;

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
                                            float yRot, float xRot, int steps, boolean teleport) {
        this.solosync$dispatchEntityLerp(entity, x, y, z, yRot, xRot, steps, teleport);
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
            entity.lerpHeadTo(yHeadRot, 1);
            return;
        }
        entity.lerpHeadTo(yHeadRot, steps);
    }

    @Inject(
            method = "handleRemoveEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/game/ClientboundRemoveEntitiesPacket;getEntityIds()[I",
                    shift = At.Shift.BEFORE
            )
    )
    private void solosync$captureRemovingFallingBlocks(ClientboundRemoveEntitiesPacket packet, CallbackInfo ci) {
        if (!SoloSyncConfig.get().smoothFallingBlockLanding || this.level == null) {
            return;
        }
        int[] ids = packet.getEntityIds();
        for (int entityId : ids) {
            Entity entity = this.level.getEntity(entityId);
            if (entity != null) {
                SoloSyncClientRuntime.onClientEntityRemoving(this.level, entity);
            }
        }
    }

    @Redirect(
            method = "handleSetEntityData",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/syncher/SynchedEntityData;assignValues(Ljava/util/List;)V"
            )
    )
    private void solosync$protectLocalPlayerInputPose(SynchedEntityData data,
                                                      List<SynchedEntityData.DataItem<?>> values,
                                                      ClientboundSetEntityDataPacket packet) {
        if (!SoloSyncConfig.get().fixRapidInputPoseDoubleBounce || this.level == null) {
            data.assignValues(values);
            return;
        }
        Entity entity = this.level.getEntity(packet.getId());
        if (!(entity instanceof LocalPlayer)) {
            data.assignValues(values);
            return;
        }
        LocalPlayer localPlayer = (LocalPlayer) entity;
        List<SynchedEntityData.DataItem<?>> filtered =
                SoloSyncClientRuntime.filterLocalPlayerEntityData(localPlayer, values);
        data.assignValues(filtered);
    }

    @Unique
    private void solosync$dispatchEntityLerp(Entity entity, double x, double y, double z,
                                             float yRot, float xRot, int steps, boolean teleport) {
        if (!SoloSyncClientRuntime.isZeroTickSyncActive() || entity instanceof LocalPlayer) {
            entity.lerpTo(x, y, z, yRot, xRot, steps, teleport);
            return;
        }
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
        int zeroTickSteps = MobAnimationMath.chooseZeroTickSteps(entity.yRot, yRot);
        entity.lerpTo(x, y, z, yRot, xRot, zeroTickSteps, teleport);
    }
}
