/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.3 怪物扎堆且无法抵达目标时寻路卡住检测修复 Mixin（MC-311883）。
 * 复刻 26.4 PathNavigation 修复：仅在路径真实变化或推进至下一节点时重置卡住检测计时器，
 * 避免大量怪物反复重算同一条不可达路径而无限刷新计时，从而缓解群体剧烈抖动与互相滑步。
 */
@Mixin(PathNavigation.class)
public abstract class PathNavigationMixin {

    @Shadow
    protected @Nullable Path path;

    @Shadow
    protected int tick;

    @Shadow
    protected int lastStuckCheck;

    @Shadow
    protected Vec3 lastStuckCheckPos;

    @Shadow
    protected abstract Vec3 getTempMobPos();

    @Unique
    private boolean solosync$restoreStuckCheckOnReturn = false;

    @Unique
    private int solosync$savedLastStuckCheck = 0;

    @Unique
    private Vec3 solosync$savedLastStuckCheckPos = Vec3.ZERO;

    @Inject(method = "moveTo(Lnet/minecraft/world/level/pathfinder/Path;D)Z", at = @At("HEAD"))
    private void solosync$captureStuckCheckBeforeMoveTo(@Nullable Path newPath, double speedModifier,
                                                        CallbackInfoReturnable<Boolean> cir) {
        this.solosync$restoreStuckCheckOnReturn = false;
        if (!SoloSyncConfig.get().fixCrowdPathStuckJitter) {
            return;
        }
        if (newPath != null && newPath.sameAs(this.path)) {
            this.solosync$restoreStuckCheckOnReturn = true;
            this.solosync$savedLastStuckCheck = this.lastStuckCheck;
            this.solosync$savedLastStuckCheckPos = this.lastStuckCheckPos;
        }
    }

    @Inject(method = "moveTo(Lnet/minecraft/world/level/pathfinder/Path;D)Z", at = @At("RETURN"))
    private void solosync$restoreStuckCheckIfPathUnchanged(@Nullable Path newPath, double speedModifier,
                                                           CallbackInfoReturnable<Boolean> cir) {
        if (this.solosync$restoreStuckCheckOnReturn) {
            this.solosync$restoreStuckCheckOnReturn = false;
            this.lastStuckCheck = this.solosync$savedLastStuckCheck;
            this.lastStuckCheckPos = this.solosync$savedLastStuckCheckPos;
        }
    }

    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/pathfinder/Path;advance()V",
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$resetStuckCheckOnTickAdvance(CallbackInfo ci) {
        if (SoloSyncConfig.get().fixCrowdPathStuckJitter) {
            this.lastStuckCheck = this.tick;
            this.lastStuckCheckPos = this.getTempMobPos();
        }
    }

    @Inject(
            method = "followThePath",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/pathfinder/Path;advance()V",
                    shift = At.Shift.AFTER
            )
    )
    private void solosync$resetStuckCheckOnFollowAdvance(CallbackInfo ci) {
        if (SoloSyncConfig.get().fixCrowdPathStuckJitter) {
            this.lastStuckCheck = this.tick;
            this.lastStuckCheckPos = this.getTempMobPos();
        }
    }
}
