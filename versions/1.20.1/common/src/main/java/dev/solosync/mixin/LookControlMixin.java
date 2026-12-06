package dev.solosync.mixin;

import dev.solosync.core.MobAnimationMath;
import dev.solosync.core.SoloSyncConfig;
import net.minecraft.world.entity.ai.control.LookControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.20.1 生物头部转向平滑减速缓停 Mixin。
 */
@Mixin(LookControl.class)
public abstract class LookControlMixin {

    @Inject(method = "rotateTowards", at = @At("HEAD"), cancellable = true)
    private void solosync$easeHeadRotation(float from, float to, float maxDelta, CallbackInfoReturnable<Float> cir) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.smoothMobHeadRotation) {
            return;
        }
        cir.setReturnValue(MobAnimationMath.stepEasedHeadRotation(from, to, maxDelta, cfg.mobHeadSlowZoneDegrees));
    }
}
