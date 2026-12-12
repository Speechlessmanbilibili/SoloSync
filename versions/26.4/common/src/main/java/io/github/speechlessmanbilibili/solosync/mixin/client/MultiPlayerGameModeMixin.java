/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.GameType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.4 创造模式攻击实体切回生存模式残留 5 刻方块破坏延迟修复 Mixin（MC-312035 与 MC-313885）。
 * 原版在创造模式调用 attack() 时设置 destroyDelay = 5，但仅在持续挖掘调用 continueDestroyBlock() 时递减该值，
 * 导致空闲等待或切回生存后首次破坏方块无故停顿 250 ms。
 * 此处在切出创造模式时即时清零，并在创造模式未持续挖掘的空闲刻正常衰减，避免干扰创造连拆原有 5 刻节奏。
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {

    @Shadow
    private GameType localPlayerMode;

    @Shadow
    private int destroyDelay;

    @Shadow
    private boolean isDestroying;

    /** 标记上一刻按键阶段是否触发过创造模式起掘或持续挖掘，避免 tick() 与 continueDestroyBlock() 重复递减 */
    @Unique
    private boolean solosync$miningStepConsumed = false;

    @Inject(method = "setLocalMode(Lnet/minecraft/world/level/GameType;Lnet/minecraft/world/level/GameType;)V", at = @At("TAIL"))
    private void solosync$clearStaleDelayOnModeInit(GameType mode, @Nullable GameType previousMode, CallbackInfo ci) {
        if (SoloSyncConfig.get().fixCreativeAttackBreakDelay && mode != null && !mode.isCreative()) {
            this.destroyDelay = 0;
            this.solosync$miningStepConsumed = false;
        }
    }

    @Inject(method = "setLocalMode(Lnet/minecraft/world/level/GameType;)V", at = @At("TAIL"))
    private void solosync$clearStaleDelayOnModeChange(GameType mode, CallbackInfo ci) {
        if (SoloSyncConfig.get().fixCreativeAttackBreakDelay && mode != null && !mode.isCreative()) {
            this.destroyDelay = 0;
            this.solosync$miningStepConsumed = false;
        }
    }

    @Inject(method = "startDestroyBlock", at = @At("TAIL"))
    private void solosync$markCreativeStartMining(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (this.localPlayerMode != null && this.localPlayerMode.isCreative() && this.destroyDelay > 0) {
            this.solosync$miningStepConsumed = true;
        }
    }

    @Inject(method = "continueDestroyBlock", at = @At("TAIL"))
    private void solosync$markCreativeContinueMining(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (this.localPlayerMode != null && this.localPlayerMode.isCreative() && this.destroyDelay > 0) {
            this.solosync$miningStepConsumed = true;
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void solosync$decayIdleCreativeDestroyDelay(CallbackInfo ci) {
        boolean consumedByMining = this.solosync$miningStepConsumed;
        this.solosync$miningStepConsumed = false;
        if (consumedByMining) {
            return;
        }
        if (SoloSyncConfig.get().fixCreativeAttackBreakDelay
                && this.localPlayerMode != null
                && this.localPlayerMode.isCreative()
                && this.destroyDelay > 0
                && !this.isDestroying) {
            this.destroyDelay--;
        }
    }
}
