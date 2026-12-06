package dev.solosync.mixin;

import dev.solosync.core.SoloSyncConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.SquidEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.TrackedEntity;
import net.minecraft.world.server.ServerWorld;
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
 * 1.16.5 Forge 服务端实体同步节流优化 Mixin。
 * 涵盖纯本地单人每刻同步（自动避开局域网联机与画、物品展示框等静止实体）、
 * 近战击退跨刻跟进（MC-297196）、弹射物首刻同步与鱿鱼游动同步（MC-225422）。
 */
@Mixin(TrackedEntity.class)
public abstract class ServerEntityMixin {

    /** 静止挂件等极低频实体的原版同步周期阈值（原版画与展示框为 Integer.MAX_VALUE） */
    private static final int STATIC_ENTITY_INTERVAL_THRESHOLD = 1000;

    @Shadow
    private long xp;

    @Shadow
    private long yp;

    @Shadow
    private long zp;

    @Shadow
    @Final
    private ServerWorld level;

    @Shadow
    @Final
    private Entity entity;

    @Shadow
    @Final
    private int updateInterval;

    @Shadow
    private int tickCount;

    @Unique
    private int solosync$impulseFollowUpTicks = 0;

    @Inject(method = "sendChanges", at = @At("HEAD"))
    private void solosync$trackKnockbackImpulse(CallbackInfo ci) {
        if (SoloSyncConfig.get().fixKnockbackSyncDelay && this.entity.hasImpulse) {
            this.solosync$impulseFollowUpTicks = 2;
        }
    }

    @Redirect(
            method = "sendChanges",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/world/TrackedEntity;updateInterval:I",
                    opcode = Opcodes.GETFIELD
            )
    )
    private int solosync$adjustUpdateInterval(TrackedEntity instance) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (this.updateInterval <= 0) {
            return this.updateInterval;
        }
        if (this.updateInterval >= STATIC_ENTITY_INTERVAL_THRESHOLD) {
            // 修复 MC-44654：末地水晶、药水云等超长周期实体被传送或活塞推动时，仅在编码位移达到原版发送阈值（平方和 >= 128）时放行同步 1 次
            if (cfg.fixStaticEntityTeleportSync && this.tickCount > 0) {
                long dx = MathHelper.lfloor(this.entity.getX() * 4096.0D) - this.xp;
                long dy = MathHelper.lfloor(this.entity.getY() * 4096.0D) - this.yp;
                long dz = MathHelper.lfloor(this.entity.getZ() * 4096.0D) - this.zp;
                if (Math.abs(dx) >= 12L || Math.abs(dy) >= 12L || Math.abs(dz) >= 12L
                        || (dx * dx + dy * dy + dz * dz) >= 128L) {
                    return 1;
                }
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
        if (cfg.fixEntitySpawnPhase && this.entity instanceof ProjectileEntity && this.tickCount <= 2) {
            return 1;
        }
        if (cfg.smoothSquidMovement && this.entity instanceof SquidEntity) {
            return Math.min(this.updateInterval, 2);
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
