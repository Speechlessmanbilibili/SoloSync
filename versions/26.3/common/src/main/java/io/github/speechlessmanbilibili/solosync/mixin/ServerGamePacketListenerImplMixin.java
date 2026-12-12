/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.3 幽灵方块脚下补同步时序修复 Mixin（MC-311727）。
 * 原版 26.3 在 handlePlayerPositionChange 中于 player.move() 更新坐标之前调用 forceSendPlayerSupportBlocks()，
 * 导致偶尔重新同步旧位置方块并白白消耗 200 刻冷却。此处与 26.4 一致延后至 player.move() 完成之后执行。
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {

    @Unique
    private boolean solosync$deferredSupportBlocksResync = false;

    @Shadow
    private void forceSendPlayerSupportBlocks() {
        throw new AssertionError();
    }

    @Inject(method = "handlePlayerPositionChange", at = @At("HEAD"))
    private void solosync$clearDeferredSupportResync(double requestedX, double requestedY, double requestedZ,
                                                     float requestedYRot, float requestedXRot,
                                                     boolean isOnGround, boolean horizontalCollision,
                                                     CallbackInfo ci) {
        this.solosync$deferredSupportBlocksResync = false;
    }

    @Redirect(
            method = "handlePlayerPositionChange",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;forceSendPlayerSupportBlocks()V"
            )
    )
    private void solosync$deferSupportBlocksUntilAfterMove(ServerGamePacketListenerImpl self) {
        if (SoloSyncConfig.get().fixGhostBlockAndItemFrameSync) {
            this.solosync$deferredSupportBlocksResync = true;
            return;
        }
        this.forceSendPlayerSupportBlocks();
    }

    @Inject(
            method = "handlePlayerPositionChange",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerPlayer;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$flushDeferredSupportBlocksAfterMove(double requestedX, double requestedY, double requestedZ,
                                                              float requestedYRot, float requestedXRot,
                                                              boolean isOnGround, boolean horizontalCollision,
                                                              CallbackInfo ci) {
        if (this.solosync$deferredSupportBlocksResync) {
            this.solosync$deferredSupportBlocksResync = false;
            this.forceSendPlayerSupportBlocks();
        }
    }
}
