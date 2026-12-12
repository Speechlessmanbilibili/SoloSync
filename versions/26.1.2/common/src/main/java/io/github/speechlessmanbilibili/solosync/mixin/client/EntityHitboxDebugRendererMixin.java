/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1.2 调试用服务端真实碰撞箱渲染 Mixin。
 * 当单人模式启用 renderServerHitboxes 配置时，绘制内置服务端实体对应的真实绿色碰撞箱。
 */
@Mixin(EntityHitboxDebugRenderer.class)
public abstract class EntityHitboxDebugRendererMixin {

    @Shadow
    protected abstract @Nullable Entity getServerEntity(Entity entity);

    @Shadow
    protected abstract void showHitboxes(Entity entity, float partialTicks, boolean isServerEntity);

    @Inject(method = "showHitboxes", at = @At("TAIL"))
    private void solosync$showServerSideHitbox(Entity entity, float partialTicks, boolean isServerEntity, CallbackInfo ci) {
        if (isServerEntity || !SoloSyncConfig.get().renderServerHitboxes || !SoloSyncClientRuntime.isLocalSingleplayer()) {
            return;
        }
        try {
            Entity serverEntity = this.getServerEntity(entity);
            if (serverEntity != null) {
                this.showHitboxes(serverEntity, 1.0F, true);
            }
        } catch (Throwable ignored) {
            // 调试绘制跨线程读取内置服务端实体表时偶发并发异常则静默跳过，避免中断帧渲染
        }
    }
}
