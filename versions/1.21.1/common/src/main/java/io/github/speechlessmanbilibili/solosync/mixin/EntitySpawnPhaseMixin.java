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
 * 实体生成相位对齐 Mixin。
 * 修正客户端通过生成包创建实体时，上一刻坐标与旋转未与初始状态同步导致的生成首刻回弹。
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
