/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.4 客户端生物头部旋转零刻同步适配 Mixin。
 * 26.4 将 Entity.lerpHeadTo(float, int) 精简为单参数并在 LivingEntity 内部固定写入 lerpHeadSteps = 3，
 * 故在客户端专用的 LivingEntity.lerpHeadTo 尾部按当前同步与 LOD 策略动态收敛头转步数。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityHeadLerpMixin {

    @Shadow
    protected int lerpHeadSteps;

    @Inject(method = "lerpHeadTo", at = @At("TAIL"))
    private void solosync$tuneClientHeadLerpSteps(float yHeadRot, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide() || self instanceof LocalPlayer) {
            return;
        }
        if (SoloSyncClientRuntime.isZeroTickSyncActive()) {
            this.lerpHeadSteps = SoloSyncClientRuntime.resolveClientHeadLerpSteps(self, this.lerpHeadSteps);
        }
    }
}
