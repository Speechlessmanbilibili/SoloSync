package io.github.speechlessmanbilibili.solosync.mixin;

import io.github.speechlessmanbilibili.solosync.access.GhastSwellAccessor;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 生物每刻客户端平滑扩展 Mixin，驱动恶魂客户端蓄力膨胀动画状态更新。
 */
@Mixin(EntityLivingBase.class)
public abstract class EntityLivingBaseMixin {

    @Inject(method = "onUpdate", at = @At("TAIL"))
    private void solosync$tickClientAnimations(CallbackInfo ci) {
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        if (self.world == null || !self.world.isRemote) {
            return;
        }
        if (SoloSyncConfig.get().ghastChargeSwellAnimation && self instanceof GhastSwellAccessor) {
            ((GhastSwellAccessor) self).solosync$tickClientChargeSwell();
        }
    }
}
