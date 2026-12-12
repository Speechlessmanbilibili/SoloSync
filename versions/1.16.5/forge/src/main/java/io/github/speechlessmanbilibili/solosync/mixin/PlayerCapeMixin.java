/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Forge 玩家出生、重生首刻及大距离传送时的披风坐标对齐 Mixin（MC-238971）。
 * 修复原版 moveCloak() 首刻从 (0, 0, 0) 拉扯以及超过 10 格瞬移时缺少 else 分支仍累加 0.25 倍位移的问题。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerCapeMixin {

    @Shadow
    public double xCloakO;
    @Shadow
    public double yCloakO;
    @Shadow
    public double zCloakO;
    @Shadow
    public double xCloak;
    @Shadow
    public double yCloak;
    @Shadow
    public double zCloak;

    @Unique
    private boolean solosync$cloakInitialized = false;

    @Inject(method = "moveCloak", at = @At("HEAD"), cancellable = true)
    private void solosync$fixCapeSpawnAndTeleport(CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixCapeSpawnAndElytraJitter) {
            this.solosync$cloakInitialized = true;
            return;
        }
        PlayerEntity self = (PlayerEntity) (Object) this;
        double x = self.getX();
        double y = self.getY();
        double z = self.getZ();
        if (!this.solosync$cloakInitialized) {
            this.solosync$cloakInitialized = true;
            this.xCloak = x;
            this.yCloak = y;
            this.zCloak = z;
            this.xCloakO = x;
            this.yCloakO = y;
            this.zCloakO = z;
            ci.cancel();
            return;
        }
        this.xCloakO = this.xCloak;
        this.yCloakO = this.yCloak;
        this.zCloakO = this.zCloak;
        double dx = x - this.xCloak;
        double dy = y - this.yCloak;
        double dz = z - this.zCloak;
        if (dx > 10.0D || dx < -10.0D) {
            this.xCloak = x;
            this.xCloakO = this.xCloak;
        } else {
            this.xCloak += dx * 0.25D;
        }
        if (dy > 10.0D || dy < -10.0D) {
            this.yCloak = y;
            this.yCloakO = this.yCloak;
        } else {
            this.yCloak += dy * 0.25D;
        }
        if (dz > 10.0D || dz < -10.0D) {
            this.zCloak = z;
            this.zCloakO = this.zCloak;
        } else {
            this.zCloak += dz * 0.25D;
        }
        ci.cancel();
    }
}
