/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.WitherHeadRotationAccessor;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.model.WitherBossModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 凋灵模型偏心、尾部对齐及副头左右映射与旋转插值修复 Mixin。
 *
 * <p>修复原版三个已知模型问题：
 * <ol>
 *   <li>脊柱与尾部基准 X 偏移由 -2.0F 修正为 -1.5F，使 3 像素宽脊柱关于对称轴精确居中。</li>
 *   <li>两侧 6x6x6 副头方块边界改为 [-3, +3] 并对称枢轴定位在 (-9, 3, -1) 与 (+9, 3, -1)，消除偏心旋转。</li>
 *   <li>修正原版 prepareMobModel 中左右副头索引对调（index 0 为左侧、index 1 为右侧）并补齐局部刻插值。</li>
 * </ol>
 */
@Mixin(WitherBossModel.class)
public abstract class WitherBossModelMixin<T extends WitherBoss> {

    @Shadow
    @Final
    private ModelPart rightHead;

    @Shadow
    @Final
    private ModelPart leftHead;

    @Shadow
    @Final
    private ModelPart ribcage;

    @Shadow
    @Final
    private ModelPart tail;

    /** 记录本模型实例构建时脊柱是否处于居中烘焙位置，避免配置热切换后尾部与脊柱脱节 */
    @Unique
    private boolean solosync$centeredGeometryBaked = false;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void solosync$detectBakedGeometry(ModelPart root, CallbackInfo ci) {
        this.solosync$centeredGeometryBaked = Math.abs(this.ribcage.x + 1.5F) < 0.01F;
    }

    @Inject(method = "createBodyLayer", at = @At("HEAD"), cancellable = true)
    private static void solosync$createCenteredBodyLayer(CubeDeformation deformation, CallbackInfoReturnable<LayerDefinition> cir) {
        if (!SoloSyncConfig.get().fixWitherModelAndHeads) {
            return;
        }
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild(
                "shoulders",
                CubeListBuilder.create().texOffs(0, 16).addBox(-10.0F, 3.9F, -0.5F, 20.0F, 3.0F, 3.0F, deformation),
                PartPose.ZERO
        );
        float initRibRot = 0.20420352F;
        root.addOrReplaceChild(
                "ribcage",
                CubeListBuilder.create()
                        .texOffs(0, 22)
                        .addBox(0.0F, 0.0F, 0.0F, 3.0F, 10.0F, 3.0F, deformation)
                        .texOffs(24, 22)
                        .addBox(-4.0F, 1.5F, 0.5F, 11.0F, 2.0F, 2.0F, deformation)
                        .texOffs(24, 22)
                        .addBox(-4.0F, 4.0F, 0.5F, 11.0F, 2.0F, 2.0F, deformation)
                        .texOffs(24, 22)
                        .addBox(-4.0F, 6.5F, 0.5F, 11.0F, 2.0F, 2.0F, deformation),
                PartPose.offsetAndRotation(-1.5F, 6.9F, -0.5F, initRibRot, 0.0F, 0.0F)
        );
        root.addOrReplaceChild(
                "tail",
                CubeListBuilder.create().texOffs(12, 22).addBox(0.0F, 0.0F, 0.0F, 3.0F, 6.0F, 3.0F, deformation),
                PartPose.offsetAndRotation(
                        -1.5F,
                        6.9F + Mth.cos(initRibRot) * 10.0F,
                        -0.5F + Mth.sin(initRibRot) * 10.0F,
                        0.83252203F,
                        0.0F,
                        0.0F
                )
        );
        root.addOrReplaceChild(
                "center_head",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -4.0F, -4.0F, 8.0F, 8.0F, 8.0F, deformation),
                PartPose.ZERO
        );
        CubeListBuilder centeredSideHead = CubeListBuilder.create()
                .texOffs(32, 0)
                .addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F, deformation);
        root.addOrReplaceChild("right_head", centeredSideHead, PartPose.offset(-9.0F, 3.0F, -1.0F));
        root.addOrReplaceChild("left_head", centeredSideHead, PartPose.offset(9.0F, 3.0F, -1.0F));
        cir.setReturnValue(LayerDefinition.create(mesh, 64, 64));
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/boss/wither/WitherBoss;FFFFF)V", at = @At("TAIL"))
    private void solosync$alignTailCenter(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                                          float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!this.solosync$centeredGeometryBaked) {
            return;
        }
        this.tail.setPos(
                -1.5F,
                6.9F + Mth.cos(this.ribcage.xRot) * 10.0F,
                -0.5F + Mth.sin(this.ribcage.xRot) * 10.0F
        );
    }

    @Inject(method = "prepareMobModel(Lnet/minecraft/world/entity/boss/wither/WitherBoss;FFF)V", at = @At("HEAD"), cancellable = true)
    private void solosync$interpolateSideHeads(T entity, float limbSwing, float limbSwingAmount, float partialTick, CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixWitherModelAndHeads) {
            return;
        }
        ci.cancel();
        // 原版 getHeadX(1) 位于 +X（左头），对应内部数组索引 0；getHeadX(2) 位于 -X（右头），对应索引 1
        solosync$applyInterpolatedHead(entity, this.leftHead, 0, partialTick);
        solosync$applyInterpolatedHead(entity, this.rightHead, 1, partialTick);
    }

    private static <E extends WitherBoss> void solosync$applyInterpolatedHead(E entity, ModelPart part, int headIndex, float partialTick) {
        float currYaw = entity.getHeadYRot(headIndex);
        float currPitch = entity.getHeadXRot(headIndex);
        float prevYaw = currYaw;
        float prevPitch = currPitch;
        if (entity instanceof WitherHeadRotationAccessor accessor) {
            prevYaw = accessor.solosync$getPrevHeadYRot(headIndex);
            prevPitch = accessor.solosync$getPrevHeadXRot(headIndex);
        }
        part.yRot = MobAnimationMath.computeWitherSideHeadRelativeYawRad(
                prevYaw, currYaw, entity.yBodyRotO, entity.yBodyRot, partialTick
        );
        part.xRot = MobAnimationMath.computeWitherSideHeadPitchRad(prevPitch, currPitch, partialTick);
    }
}
