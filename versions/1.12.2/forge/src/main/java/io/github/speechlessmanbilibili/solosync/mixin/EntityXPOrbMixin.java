/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 经验球熔岩弹跳双端确定性同步修复 Mixin（MC-302022）。
 * 在 onUpdate() 的熔岩弹跳分支紧接播放灼烧音效前覆写随机速度，
 * 改用实体 UUID 与世界刻数合种随机器计算确定性弹跳向量，并置位 isAirBorne 促使服务端及时同步。
 */
@Mixin(EntityXPOrb.class)
public abstract class EntityXPOrbMixin extends Entity {

    protected EntityXPOrbMixin(World worldIn) {
        super(worldIn);
    }

    @Inject(
            method = "onUpdate",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/item/EntityXPOrb;playSound(Lnet/minecraft/util/SoundEvent;FF)V"
            )
    )
    private void solosync$syncLavaBounceVelocity(CallbackInfo ci) {
        if (!SoloSyncConfig.get().fixExperienceOrbLavaDesync) {
            return;
        }
        double[] synced = MobAnimationMath.computeSyncedLavaBounceVelocity(
                this.getUniqueID().getLeastSignificantBits(),
                this.world.getTotalWorldTime()
        );
        this.motionX = synced[0];
        this.motionY = synced[1];
        this.motionZ = synced[2];
        this.isAirBorne = true;
    }
}
