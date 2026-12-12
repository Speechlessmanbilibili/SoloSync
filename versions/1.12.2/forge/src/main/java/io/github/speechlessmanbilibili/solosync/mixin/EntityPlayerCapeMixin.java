/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 玩家出生、重生首刻及大距离传送时的披风坐标对齐 Mixin（MC-238971）。
 * 修复原版 updateCape() 首刻从 (0, 0, 0) 拉扯以及超过 10 格瞬移时缺少 else 分支仍累加 0.25 倍位移的问题。
 */
@Mixin(EntityPlayer.class)
public abstract class EntityPlayerCapeMixin {

    @Shadow
    public double prevChasingPosX;
    @Shadow
    public double prevChasingPosY;
    @Shadow
    public double prevChasingPosZ;
    @Shadow
    public double chasingPosX;
    @Shadow
    public double chasingPosY;
    @Shadow
    public double chasingPosZ;

    @Unique
    private boolean solosync$cloakInitialized = false;

    @Inject(method = "updateCape", at = @At("HEAD"), cancellable = true)
    private void solosync$fixCapeSpawnAndTeleport(CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixCapeSpawnAndElytraJitter) {
            this.solosync$cloakInitialized = true;
            return;
        }
        EntityPlayer self = (EntityPlayer) (Object) this;
        if (!this.solosync$cloakInitialized) {
            this.solosync$cloakInitialized = true;
            this.chasingPosX = self.posX;
            this.chasingPosY = self.posY;
            this.chasingPosZ = self.posZ;
            this.prevChasingPosX = self.posX;
            this.prevChasingPosY = self.posY;
            this.prevChasingPosZ = self.posZ;
            ci.cancel();
            return;
        }
        this.prevChasingPosX = this.chasingPosX;
        this.prevChasingPosY = this.chasingPosY;
        this.prevChasingPosZ = this.chasingPosZ;
        double dx = self.posX - this.chasingPosX;
        double dy = self.posY - this.chasingPosY;
        double dz = self.posZ - this.chasingPosZ;
        if (dx > 10.0D || dx < -10.0D) {
            this.chasingPosX = self.posX;
            this.prevChasingPosX = this.chasingPosX;
        } else {
            this.chasingPosX += dx * 0.25D;
        }
        if (dy > 10.0D || dy < -10.0D) {
            this.chasingPosY = self.posY;
            this.prevChasingPosY = this.chasingPosY;
        } else {
            this.chasingPosY += dy * 0.25D;
        }
        if (dz > 10.0D || dz < -10.0D) {
            this.chasingPosZ = self.posZ;
            this.prevChasingPosZ = this.chasingPosZ;
        } else {
            this.chasingPosZ += dz * 0.25D;
        }
        ci.cancel();
    }
}
