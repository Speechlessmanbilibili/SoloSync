package dev.solosync.mixin;

import dev.solosync.core.SoloSyncConfig;
import dev.solosync.core.TickLockstepController;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityTracker;
import net.minecraft.entity.EntityTrackerEntry;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.passive.EntitySquid;
import net.minecraft.server.MinecraftServer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 1.12.2 服务端实体同步节流优化 Mixin。
 * 涵盖纯本地单人每刻同步（自动避开局域网联机与画、物品展示框等静止实体）、
 * 近战击退跨刻跟进（MC-297196）、弹射物首刻同步与鱿鱼游动同步（MC-225422）。
 */
@Mixin(EntityTrackerEntry.class)
public abstract class EntityTrackerEntryMixin {

    /** 静止挂件等极低频实体的原版同步周期阈值（原版画与展示框为 Integer.MAX_VALUE） */
    private static final int STATIC_ENTITY_INTERVAL_THRESHOLD = 1000;

    @Shadow
    private long encodedPosX;

    @Shadow
    private long encodedPosY;

    @Shadow
    private long encodedPosZ;

    @Shadow
    @Final
    private Entity trackedEntity;

    @Shadow
    @Final
    private int updateFrequency;

    @Shadow
    public int updateCounter;

    @Unique
    private int solosync$impulseFollowUpTicks = 0;

    @Inject(method = "updatePlayerList", at = @At("HEAD"))
    private void solosync$trackKnockbackImpulse(List<?> players, CallbackInfo ci) {
        if (SoloSyncConfig.get().fixKnockbackSyncDelay && this.trackedEntity.velocityChanged) {
            this.solosync$impulseFollowUpTicks = 2;
        }
    }

    @Redirect(
            method = "updatePlayerList",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/entity/EntityTrackerEntry;updateFrequency:I",
                    opcode = Opcodes.GETFIELD
            )
    )
    private int solosync$adjustUpdateFrequency(EntityTrackerEntry instance) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (this.updateFrequency <= 0) {
            return this.updateFrequency;
        }
        if (this.updateFrequency >= STATIC_ENTITY_INTERVAL_THRESHOLD) {
            // 修复 MC-44654：末地水晶、药水云等超长周期实体被传送或活塞推动时，仅在编码位移达到原版发送阈值（平方和 >= 128）时放行同步 1 次
            if (cfg.fixStaticEntityTeleportSync && this.updateCounter > 0) {
                long dx = EntityTracker.getPositionLong(this.trackedEntity.posX) - this.encodedPosX;
                long dy = EntityTracker.getPositionLong(this.trackedEntity.posY) - this.encodedPosY;
                long dz = EntityTracker.getPositionLong(this.trackedEntity.posZ) - this.encodedPosZ;
                if (Math.abs(dx) >= 12L || Math.abs(dy) >= 12L || Math.abs(dz) >= 12L
                        || (dx * dx + dy * dy + dz * dz) >= 128L) {
                    return 1;
                }
            }
            return this.updateFrequency;
        }
        MinecraftServer server = this.trackedEntity.world != null
                ? this.trackedEntity.world.getMinecraftServer()
                : null;
        if (cfg.syncEntityPositionsEveryTick
                && server != null
                && server.isSinglePlayer()
                && !server.isDedicatedServer()
                && TickLockstepController.getInstance().isSingleplayerSessionActive()) {
            return 1;
        }
        if (cfg.fixKnockbackSyncDelay && this.solosync$impulseFollowUpTicks > 0) {
            return 1;
        }
        if (cfg.fixEntitySpawnPhase && this.trackedEntity instanceof IProjectile && this.updateCounter <= 2) {
            return 1;
        }
        if (cfg.smoothSquidMovement && this.trackedEntity instanceof EntitySquid) {
            return Math.min(this.updateFrequency, 2);
        }
        return this.updateFrequency;
    }

    @Inject(method = "updatePlayerList", at = @At("TAIL"))
    private void solosync$decayImpulseFollowUp(List<?> players, CallbackInfo ci) {
        if (this.solosync$impulseFollowUpTicks > 0) {
            this.solosync$impulseFollowUpTicks--;
        }
    }
}
