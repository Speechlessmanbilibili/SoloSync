/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1.2 物品展示框传送与修改朝向视觉不同步修复 Mixin（MC-311788 与 MC-299060）。
 * 复刻 26.4 修复：移除 recalculateBoundingBox() 中破坏同步基准的冗余 syncPacketPositionCodec 调用，
 * 并在 recreateFromPacket() 末尾补齐 setOldPosAndRot() 防止首刻跳变。
 */
@Mixin(ItemFrame.class)
public abstract class ItemFrameMixin {

    @Redirect(
            method = "recalculateBoundingBox",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/decoration/ItemFrame;syncPacketPositionCodec(DDD)V"
            )
    )
    private void solosync$skipRedundantCodecSync(ItemFrame self, double x, double y, double z) {
        if (!SoloSyncConfig.get().fixGhostBlockAndItemFrameSync) {
            self.syncPacketPositionCodec(x, y, z);
        }
    }

    @Inject(method = "recreateFromPacket", at = @At("TAIL"))
    private void solosync$alignPrevPosAndRotAfterRecreate(ClientboundAddEntityPacket packet, CallbackInfo ci) {
        if (SoloSyncConfig.get().fixGhostBlockAndItemFrameSync) {
            ((ItemFrame) (Object) this).setOldPosAndRot();
        }
    }
}
