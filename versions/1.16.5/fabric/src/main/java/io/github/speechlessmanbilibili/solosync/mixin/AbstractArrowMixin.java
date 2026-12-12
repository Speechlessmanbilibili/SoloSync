/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.AbstractArrowGroundAccessor;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Fabric 移动射击与攻击移动生物时的客户端箭矢误撞反弹修复（MC-280250 与 MC-302221）及插地状态访问 Mixin。
 */
@Mixin(AbstractArrow.class)
public abstract class AbstractArrowMixin implements AbstractArrowGroundAccessor {

    @Shadow
    protected boolean inGround;

    @Override
    public boolean solosync$isInGround() {
        return this.inGround;
    }

    @Inject(method = "onHitEntity", at = @At("HEAD"), cancellable = true)
    private void solosync$preventClientFalseDeflection(EntityHitResult result, CallbackInfo ci) {
        AbstractArrow self = (AbstractArrow) (Object) this;
        if (self.level.isClientSide && SoloSyncConfig.get().fixMovingProjectileClientDeflection) {
            ci.cancel();
        }
    }
}
