/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.EntityArrowGroundAccessor;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.util.math.RayTraceResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 移动射击与攻击移动生物时的客户端箭矢误撞反弹修复（MC-280250 与 MC-302221）及插地状态访问 Mixin。
 */
@Mixin(EntityArrow.class)
public abstract class EntityArrowMixin implements EntityArrowGroundAccessor {

    @Shadow
    protected boolean inGround;

    @Override
    public boolean solosync$isInGround() {
        return this.inGround;
    }

    @Inject(method = "onHit", at = @At("HEAD"), cancellable = true)
    private void solosync$preventClientFalseDeflection(RayTraceResult raytraceResultIn, CallbackInfo ci) {
        EntityArrow self = (EntityArrow) (Object) this;
        if (self.world != null
                && self.world.isRemote
                && raytraceResultIn != null
                && raytraceResultIn.entityHit != null
                && SoloSyncConfig.get().fixMovingProjectileClientDeflection) {
            ci.cancel();
        }
    }
}
