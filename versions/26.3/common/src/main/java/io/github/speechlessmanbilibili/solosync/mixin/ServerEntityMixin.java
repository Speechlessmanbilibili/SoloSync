package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.UpdateInterval;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.3 服务端实体同步节流优化 Mixin。
 * 适配 26.3 的 UpdateInterval，涵盖单人每刻同步、近战击退跨刻跟进（MC-297196）与弹射物首刻同步。
 */
@Mixin(ServerEntity.class)
public abstract class ServerEntityMixin {

    @Shadow
    @Final
    private ServerLevel level;

    @Shadow
    @Final
    private Entity entity;

    @Shadow
    private int tickCount;

    @Unique
    private int solosync$impulseFollowUpTicks = 0;

    @Inject(method = "sendChanges", at = @At("HEAD"))
    private void solosync$trackKnockbackImpulse(CallbackInfo ci) {
        if (SoloSyncConfig.get().fixKnockbackSyncDelay && this.entity.needsSync) {
            this.solosync$impulseFollowUpTicks = 2;
        }
    }

    @Redirect(
            method = "sendChanges",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/UpdateInterval;test(I)Z"
            )
    )
    private boolean solosync$shouldSyncThisTick(UpdateInterval interval, int currentTickCount) {
        if (interval == UpdateInterval.NEVER) {
            return false;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        MinecraftServer server = this.level.getServer();
        if (cfg.syncEntityPositionsEveryTick && server.isSingleplayer() && !server.isPublished()) {
            return true;
        }
        if (cfg.fixKnockbackSyncDelay && this.solosync$impulseFollowUpTicks > 0) {
            return true;
        }
        if (cfg.fixEntitySpawnPhase && this.entity instanceof Projectile && this.tickCount <= 2) {
            return true;
        }
        return interval.test(currentTickCount);
    }

    @Inject(method = "sendChanges", at = @At("TAIL"))
    private void solosync$decayImpulseFollowUp(CallbackInfo ci) {
        if (this.solosync$impulseFollowUpTicks > 0) {
            this.solosync$impulseFollowUpTicks--;
        }
    }
}
