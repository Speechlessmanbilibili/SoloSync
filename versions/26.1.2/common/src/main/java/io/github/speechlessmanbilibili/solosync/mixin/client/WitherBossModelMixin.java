/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.monster.wither.WitherBossModel;
import net.minecraft.client.renderer.entity.state.WitherRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.1.2 凋灵模型偏心、尾部对齐与副头左右索引修复 Mixin。
 */
@Mixin(WitherBossModel.class)
public abstract class WitherBossModelMixin {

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

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/WitherRenderState;)V", at = @At("TAIL"))
    private void solosync$fixTailAndSideHeadIndices(WitherRenderState state, CallbackInfo ci) {
        if (this.solosync$centeredGeometryBaked) {
            this.tail.setPos(
                    -1.5F,
                    6.9F + Mth.cos(this.ribcage.xRot) * 10.0F,
                    -0.5F + Mth.sin(this.ribcage.xRot) * 10.0F
            );
        }
        if (!SoloSyncConfig.get().fixWitherModelAndHeads) {
            return;
        }
        // 修正左右副头映射：索引 0 对应左头（+X），索引 1 对应右头（-X）
        this.leftHead.yRot = Mth.wrapDegrees(state.yHeadRots[0] - state.bodyRot) * ((float) Math.PI / 180.0F);
        this.leftHead.xRot = state.xHeadRots[0] * ((float) Math.PI / 180.0F);
        this.rightHead.yRot = Mth.wrapDegrees(state.yHeadRots[1] - state.bodyRot) * ((float) Math.PI / 180.0F);
        this.rightHead.xRot = state.xHeadRots[1] * ((float) Math.PI / 180.0F);
    }
}
