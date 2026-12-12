/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 26.3 服务端延迟破坏方块同步传参修复 Mixin（MC-311994）。
 * 原版 26.3 将 incrementDestroyProgress 的第三参数语义改为已耗挖掘刻数，却在 hasDelayedDestroy 分支
 * 遗漏扣除起始刻而直接传入绝对刻数 delayedTickStart，导致在线久时秒破、新进服时停滞。此处与 26.4 一致改为 gameTicks - delayedTickStart。
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {

    @Shadow
    private int gameTicks;

    @Shadow
    private int delayedTickStart;

    @Shadow
    private float incrementDestroyProgress(BlockState state, BlockPos pos, int ticksSpentDestroying) {
        throw new AssertionError();
    }

    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerPlayerGameMode;incrementDestroyProgress(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;I)F",
                    ordinal = 0
            )
    )
    private float solosync$passElapsedTicksOnDelayedDestroy(ServerPlayerGameMode self, BlockState state, BlockPos pos, int argTick) {
        int ticksSpent = SoloSyncConfig.get().fix263DelayedBlockBreakSync
                ? (this.gameTicks - this.delayedTickStart)
                : argTick;
        return this.incrementDestroyProgress(state, pos, ticksSpent);
    }
}
