/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.AbstractArrowGroundAccessor;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.projectile.AbstractArrowEntity;
import net.minecraft.util.math.EntityRayTraceResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5 Forge 移动射击与攻击移动生物时的客户端箭矢误撞反弹修复（MC-280250 与 MC-302221）及插地状态访问 Mixin。
 */
@Mixin(AbstractArrowEntity.class)
public abstract class AbstractArrowMixin implements AbstractArrowGroundAccessor {

    @Shadow
    protected boolean inGround;

    @Override
    public boolean solosync$isInGround() {
        return this.inGround;
    }

    @Inject(method = "onHitEntity", at = @At("HEAD"), cancellable = true)
    private void solosync$preventClientFalseDeflection(EntityRayTraceResult result, CallbackInfo ci) {
        AbstractArrowEntity self = (AbstractArrowEntity) (Object) this;
        if (self.level.isClientSide && SoloSyncConfig.get().fixMovingProjectileClientDeflection) {
            ci.cancel();
        }
    }
}
