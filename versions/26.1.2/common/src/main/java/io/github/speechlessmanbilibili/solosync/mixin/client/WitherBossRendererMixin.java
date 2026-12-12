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
import net.minecraft.client.renderer.entity.WitherBossRenderer;
import net.minecraft.client.renderer.entity.state.WitherRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1.2 凋灵副头旋转局部刻插值提取 Mixin。
 */
@Mixin(WitherBossRenderer.class)
public abstract class WitherBossRendererMixin {

    /** 凋灵左右副头数量 */
    private static final int SIDE_HEAD_COUNT = 2;

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/boss/wither/WitherBoss;Lnet/minecraft/client/renderer/entity/state/WitherRenderState;F)V", at = @At("TAIL"))
    private void solosync$extractInterpolatedWitherHeads(WitherBoss entity, WitherRenderState state, float partialTicks, CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixWitherModelAndHeads || !(entity instanceof WitherHeadRotationAccessor accessor)) {
            return;
        }
        float[] currY = entity.getHeadYRots();
        float[] currX = entity.getHeadXRots();
        int count = Math.min(
                SIDE_HEAD_COUNT,
                Math.min(Math.min(state.yHeadRots.length, state.xHeadRots.length), Math.min(currY.length, currX.length))
        );
        for (int i = 0; i < count; i++) {
            state.yHeadRots[i] = MobAnimationMath.rotLerp(partialTicks, accessor.solosync$getPrevHeadYRot(i), currY[i]);
            state.xHeadRots[i] = Mth.lerp(partialTicks, accessor.solosync$getPrevHeadXRot(i), currX[i]);
        }
    }
}
