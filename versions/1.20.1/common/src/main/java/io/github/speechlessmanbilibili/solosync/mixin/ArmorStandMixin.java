/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.20.1 盔甲架放置首刻朝向同步修复 Mixin（MC-93533 与 MC-311195）。
 * 原版 ArmorStand.setYBodyRot 与 setYHeadRot 漏写当前值 yBodyRot 且误覆写 yRotO，同时未在生成包中对齐身体与头部朝向。
 * 此处复刻 26.4 snapToYRot 逻辑并在 recreateFromPacket 中同步对齐。
 */
@Mixin(ArmorStand.class)
public abstract class ArmorStandMixin extends LivingEntity {

    protected ArmorStandMixin(EntityType<? extends LivingEntity> type, Level level) {
        super(type, level);
    }

    @Unique
    private void solosync$snapToYRot(float yRot) {
        this.yBodyRot = yRot;
        this.yBodyRotO = yRot;
        this.yHeadRot = yRot;
        this.yHeadRotO = yRot;
    }

    @Inject(method = "setYBodyRot", at = @At("HEAD"), cancellable = true)
    private void solosync$syncBodyRotOnSetBody(float yBodyRot, CallbackInfo ci) {
        if (SoloSyncConfig.get().fixArmorStandSpawnRotation) {
            this.solosync$snapToYRot(yBodyRot);
            ci.cancel();
        }
    }

    @Inject(method = "setYHeadRot", at = @At("HEAD"), cancellable = true)
    private void solosync$syncBodyRotOnSetHead(float yHeadRot, CallbackInfo ci) {
        if (SoloSyncConfig.get().fixArmorStandSpawnRotation) {
            this.solosync$snapToYRot(yHeadRot);
            ci.cancel();
        }
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        if (SoloSyncConfig.get().fixArmorStandSpawnRotation) {
            this.solosync$snapToYRot(this.getYRot());
        }
    }
}
