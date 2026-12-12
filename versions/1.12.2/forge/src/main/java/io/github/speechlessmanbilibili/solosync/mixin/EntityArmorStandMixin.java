/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 盔甲架放置首刻朝向同步修复 Mixin（MC-93533 与 MC-311195）。
 * 原版 EntityArmorStand.setRenderYawOffset 与 setRotationYawHead 漏写当前值 renderYawOffset 且误覆写 prevRotationYaw。
 * 此处复刻 26.4 snapToYRot 逻辑同步写入身体与头部朝向并取消原版误写。
 */
@Mixin(EntityArmorStand.class)
public abstract class EntityArmorStandMixin extends EntityLivingBase {

    protected EntityArmorStandMixin(World worldIn) {
        super(worldIn);
    }

    @Unique
    private void solosync$snapToYRot(float yRot) {
        this.renderYawOffset = yRot;
        this.prevRenderYawOffset = yRot;
        this.rotationYawHead = yRot;
        this.prevRotationYawHead = yRot;
    }

    @Inject(method = "setRenderYawOffset", at = @At("HEAD"), cancellable = true)
    private void solosync$syncBodyRotOnSetBody(float offset, CallbackInfo ci) {
        if (SoloSyncConfig.get().fixArmorStandSpawnRotation) {
            this.solosync$snapToYRot(offset);
            ci.cancel();
        }
    }

    @Inject(method = "setRotationYawHead", at = @At("HEAD"), cancellable = true)
    private void solosync$syncBodyRotOnSetHead(float rotation, CallbackInfo ci) {
        if (SoloSyncConfig.get().fixArmorStandSpawnRotation) {
            this.solosync$snapToYRot(rotation);
            ci.cancel();
        }
    }
}
