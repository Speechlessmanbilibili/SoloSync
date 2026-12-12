/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.entity.ClientAvatarState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.4 玩家出生与重生首刻披风坐标对齐 Mixin（MC-238971）。
 * 原版 ClientAvatarState 初始披风坐标为 (0, 0, 0)，首次调用 moveCloak 时会产生剧烈甩动与插值拉扯。
 */
@Mixin(ClientAvatarState.class)
public abstract class ClientAvatarStateMixin {

    @Shadow
    private double xCloak;
    @Shadow
    private double yCloak;
    @Shadow
    private double zCloak;
    @Shadow
    private double xCloakO;
    @Shadow
    private double yCloakO;
    @Shadow
    private double zCloakO;

    @Unique
    private boolean solosync$cloakInitialized = false;

    @Inject(method = "moveCloak", at = @At("HEAD"), cancellable = true)
    private void solosync$initializeCloakOnFirstTick(Vec3 pos, CallbackInfo ci) {
        if (!this.solosync$cloakInitialized) {
            this.solosync$cloakInitialized = true;
            if (SoloSyncConfig.get().fixCapeSpawnAndElytraJitter && pos != null) {
                this.xCloak = pos.x();
                this.yCloak = pos.y();
                this.zCloak = pos.z();
                this.xCloakO = pos.x();
                this.yCloakO = pos.y();
                this.zCloakO = pos.z();
                ci.cancel();
            }
        }
    }
}
