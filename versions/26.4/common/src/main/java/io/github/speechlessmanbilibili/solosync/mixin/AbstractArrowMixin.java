/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.AbstractArrowGroundAccessor;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 26.4 箭矢与三叉戟插地状态暴露 Mixin，供单人实体同步 LOD 跳过静止插地箭矢的 20 倍发包放大。
 */
@Mixin(AbstractArrow.class)
public abstract class AbstractArrowMixin implements AbstractArrowGroundAccessor {

    @Shadow
    protected abstract boolean isInGround();

    @Override
    public boolean solosync$isInGround() {
        return this.isInGround();
    }
}
