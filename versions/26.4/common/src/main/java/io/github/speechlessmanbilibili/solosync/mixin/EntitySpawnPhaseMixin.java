/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.4 实体生成相位对齐 Mixin，消除新生成实体与弹射物首刻回弹。
 * 盔甲架首刻朝向（MC-93533 与 MC-311195）及悬挂实体追踪基准（MC-311788 与 MC-299060）在 26.4 已原生修复，故不再重复介入。
 */
@Mixin(Entity.class)
public abstract class EntitySpawnPhaseMixin {

    @Shadow
    public double xo;

    @Shadow
    public double yo;

    @Shadow
    public double zo;

    @Shadow
    public double xOld;

    @Shadow
    public double yOld;

    @Shadow
    public double zOld;

    @Shadow
    public float yRotO;

    @Shadow
    public float xRotO;

    @Shadow
    public abstract double getX();

    @Shadow
    public abstract double getY();

    @Shadow
    public abstract double getZ();

    @Shadow
    public abstract float getYRot();

    @Shadow
    public abstract float getXRot();

    @Inject(method = "recreateFromPacket", at = @At("TAIL"))
    private void solosync$alignSpawnPrevState(ClientboundAddEntityPacket packet, CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixEntitySpawnPhase) {
            return;
        }
        double x = this.getX();
        double y = this.getY();
        double z = this.getZ();
        this.xo = x;
        this.yo = y;
        this.zo = z;
        this.xOld = x;
        this.yOld = y;
        this.zOld = z;

        float yRot = this.getYRot();
        float xRot = this.getXRot();
        this.yRotO = yRot;
        this.xRotO = xRot;

        if ((Object) this instanceof LivingEntity living) {
            float headRot = packet.getYHeadRot();
            living.yHeadRot = headRot;
            living.yHeadRotO = headRot;
            living.yBodyRotO = living.yBodyRot;
        }
    }
}
