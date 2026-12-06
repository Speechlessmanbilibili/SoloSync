package dev.solosync.mixin;

import dev.solosync.core.SoloSyncConfig;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.projectile.Projectile;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.21.1 服务端实体同步节流优化 Mixin。
 * <ul>
 *   <li>单人模式下将实体位置同步周期压缩至每刻 1 次。</li>
 *   <li>修复近战击退冲量 hasImpulse 与首次位移跨刻错拍导致的 1～4 刻滞后（MC-297196）。</li>
 *   <li>提升弹射物首刻、1.21.1 经验球（MC-278249）与鱿鱼（MC-225422）的同步实时性。</li>
 * </ul>
 */
@Mixin(ServerEntity.class)
public abstract class ServerEntityMixin {

    /** 击退冲量触发后强制立即同步的跟进刻数，覆盖“冲量写入刻”与“首次受击位移刻” */
    private static final int KNOCKBACK_FOLLOW_UP_TICKS = 2;

    /** 弹射物生成后即时同步的起始刻数上限 */
    private static final int PROJECTILE_SPAWN_SYNC_TICKS = 2;

    /** 经验球与鱿鱼压缩后的最大同步间隔（刻） */
    private static final int SMOOTH_ENTITY_MAX_INTERVAL = 2;

    /** 静止挂件等极低频实体的原版同步周期阈值（原版画与展示框为 Integer.MAX_VALUE） */
    private static final int STATIC_ENTITY_INTERVAL_THRESHOLD = 1000;

    /** 判定极低频静止实体确实发生位移的平方距离阈值，与原版 ServerEntity 一致（MC-44654，128 / 4096^2） */
    private static final double STATIC_MOVE_EPSILON_SQ = 7.62939453125E-6D;

    @Shadow
    @Final
    private VecDeltaCodec positionCodec;

    @Shadow
    @Final
    private ServerLevel level;

    @Shadow
    @Final
    private Entity entity;

    @Shadow
    @Final
    private int updateInterval;

    @Shadow
    private int tickCount;

    /** 击退等外力冲量发生后的跨刻跟进计数，确保首次受击位移立刻推送给客户端（MC-297196） */
    @Unique
    private int solosync$impulseFollowUpTicks = 0;

    @Inject(method = "sendChanges", at = @At("HEAD"))
    private void solosync$trackKnockbackImpulse(CallbackInfo ci) {
        if (SoloSyncConfig.get().fixKnockbackSyncDelay && this.entity.hasImpulse) {
            this.solosync$impulseFollowUpTicks = KNOCKBACK_FOLLOW_UP_TICKS;
        }
    }

    @Redirect(
            method = "sendChanges",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/server/level/ServerEntity;updateInterval:I",
                    opcode = Opcodes.GETFIELD
            )
    )
    private int solosync$adjustUpdateInterval(ServerEntity instance) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (this.updateInterval <= 0) {
            return this.updateInterval;
        }
        if (this.updateInterval >= STATIC_ENTITY_INTERVAL_THRESHOLD) {
            // 修复 MC-44654：末地水晶、药水云等超长周期实体被传送或活塞推动时，仅在位置实际变化时放行同步 1 次
            if (cfg.fixStaticEntityTeleportSync && this.tickCount > 0
                    && this.positionCodec.delta(this.entity.trackingPosition()).lengthSqr() >= STATIC_MOVE_EPSILON_SQ) {
                return 1;
            }
            return this.updateInterval;
        }
        MinecraftServer server = this.level.getServer();
        if (cfg.syncEntityPositionsEveryTick && server.isSingleplayer() && !server.isPublished()) {
            return 1;
        }
        if (cfg.fixKnockbackSyncDelay && this.solosync$impulseFollowUpTicks > 0) {
            return 1;
        }
        if (cfg.fixEntitySpawnPhase && this.entity instanceof Projectile && this.tickCount <= PROJECTILE_SPAWN_SYNC_TICKS) {
            return 1;
        }
        if (cfg.fixExperienceOrbJitter && this.entity instanceof ExperienceOrb) {
            return Math.min(this.updateInterval, SMOOTH_ENTITY_MAX_INTERVAL);
        }
        if (cfg.smoothSquidMovement && this.entity instanceof Squid) {
            return Math.min(this.updateInterval, SMOOTH_ENTITY_MAX_INTERVAL);
        }
        return this.updateInterval;
    }

    @Inject(method = "sendChanges", at = @At("TAIL"))
    private void solosync$decayImpulseFollowUp(CallbackInfo ci) {
        if (this.solosync$impulseFollowUpTicks > 0) {
            this.solosync$impulseFollowUpTicks--;
        }
    }
}
