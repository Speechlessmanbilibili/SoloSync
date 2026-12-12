/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.GhastSwellAccessor;
import io.github.speechlessmanbilibili.solosync.access.HeadYawLerpAccessor;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 生物每刻客户端平滑扩展 Mixin，驱动恶魂蓄力膨胀动画状态更新及客户端实体头部旋转平滑插值（MC-105139）。
 */
@Mixin(EntityLivingBase.class)
public abstract class EntityLivingBaseMixin implements HeadYawLerpAccessor {

    @Unique
    private double solosync$interpTargetHeadYaw;

    @Unique
    private int solosync$interpHeadSteps;

    @Override
    public void solosync$lerpHeadTo(float targetYaw, int steps) {
        this.solosync$interpTargetHeadYaw = targetYaw;
        this.solosync$interpHeadSteps = Math.max(1, steps);
    }

    @Override
    public void solosync$cancelHeadLerp() {
        this.solosync$interpHeadSteps = 0;
    }

    /**
     * 在 EntityLivingBase.onUpdate() 调用 onLivingUpdate() 之前推进客户端头部偏航插值（MC-105139）。
     * 该时机既晚于 Entity.onEntityUpdate() 保存 prevRotationYawHead、早于 onUpdate() 末尾的 ±180 度解绕，
     * 又能覆盖不调用 super.onLivingUpdate() 的 EntityOtherPlayerMP，避免联机其他玩家头部冻结。
     */
    @Inject(
            method = "onUpdate",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/EntityLivingBase;onLivingUpdate()V"
            )
    )
    private void solosync$stepClientHeadYawLerp(CallbackInfo ci) {
        if (this.solosync$interpHeadSteps <= 0) {
            return;
        }
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        if (self.world == null || !self.world.isRemote || !SoloSyncConfig.get().fix112GuiEnchantmentAndHeadLerp) {
            this.solosync$interpHeadSteps = 0;
            return;
        }
        double diff = MobAnimationMath.wrapDegrees((float) (this.solosync$interpTargetHeadYaw - self.rotationYawHead));
        self.rotationYawHead = (float) (self.rotationYawHead + diff / (double) this.solosync$interpHeadSteps);
        this.solosync$interpHeadSteps--;
    }

    @Inject(method = "onUpdate", at = @At("TAIL"))
    private void solosync$tickClientAnimations(CallbackInfo ci) {
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        if (self.world == null || !self.world.isRemote) {
            return;
        }
        if (SoloSyncConfig.get().ghastChargeSwellAnimation && self instanceof GhastSwellAccessor) {
            ((GhastSwellAccessor) self).solosync$tickClientChargeSwell();
        }
    }
}
