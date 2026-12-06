package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.21.1 移动射击与攻击移动生物时的客户端箭矢误撞反弹修复 Mixin（MC-280250 与 MC-302221）。
 * 防止客户端依据存在相位差的本地碰撞箱擅自将箭矢反向弹飞，统一由服务端权威同步包决定反弹或命中。
 */
@Mixin(AbstractArrow.class)
public abstract class AbstractArrowMixin {

    @Inject(method = "onHitEntity", at = @At("HEAD"), cancellable = true)
    private void solosync$preventClientFalseDeflection(EntityHitResult result, CallbackInfo ci) {
        AbstractArrow self = (AbstractArrow) (Object) this;
        if (self.level().isClientSide && SoloSyncConfig.get().fixMovingProjectileClientDeflection) {
            ci.cancel();
        }
    }
}
