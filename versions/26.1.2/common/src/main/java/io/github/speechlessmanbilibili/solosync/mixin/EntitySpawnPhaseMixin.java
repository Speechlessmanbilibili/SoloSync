/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.1.2 实体生成相位对齐与悬挂实体追踪基准修复（MC-311788 与 MC-299060）Mixin。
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

    @Inject(method = "trackingPosition", at = @At("HEAD"), cancellable = true)
    private void solosync$useBlockPosForHangingTracking(CallbackInfoReturnable<Vec3> cir) {
        if (!SoloSyncConfig.get().fixGhostBlockAndItemFrameSync) {
            return;
        }
        // 与 26.4 HangingEntity.trackingPosition() 一致：以附着方块整数角点作为同步编码基准，防止物品展示框传送与转向视觉双倍偏移（MC-311788 与 MC-299060）
        if ((Object) this instanceof HangingEntity hanging) {
            BlockPos attachedPos = hanging.getPos();
            if (attachedPos != null) {
                cir.setReturnValue(Vec3.atLowerCornerOf(attachedPos));
            }
        }
    }
}
