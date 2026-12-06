package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.access.SteppedInterpolationDataAccessor;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.PositionAndRotation;
import net.minecraft.world.entity.AbstractInterpolationHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.entity.SteppedInterpolationHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.3 分段步进插值器热修与单人零刻同步适配 Mixin（MC-311974 与 MC-311976）。
 */
@Mixin(SteppedInterpolationHandler.class)
public abstract class SteppedInterpolationHandlerMixin extends AbstractInterpolationHandler {

    /** 缓存实体原始插值步数，-1 表示尚未记录 */
    @Unique
    private int solosync$originalSteps = -1;

    @Shadow
    protected abstract PositionAndRotation.Mutable interpolationData();

    protected SteppedInterpolationHandlerMixin(Entity entity, int interpolationSteps) {
        super(entity, interpolationSteps);
    }

    @Inject(method = "setInterpolationLength", at = @At("TAIL"))
    private void solosync$trackCustomInterpolationLength(int steps, CallbackInfo ci) {
        this.solosync$originalSteps = steps;
    }

    @ModifyVariable(method = "startInterpolating", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private PositionPath solosync$simplifyPathOnZeroTick(PositionPath path) {
        if (!this.entity.level().isClientSide()
                || !SoloSyncClientRuntime.isEntityInNearSyncLod(this.entity)) {
            return path;
        }
        // 仅在单人近处每刻同步下直接向最新终点做短步到达，中远距 LOD 保留原版多点路径避免折线抽搐
        return PositionPath.of(path.endPosition());
    }

    @Inject(method = "startInterpolating", at = @At("HEAD"))
    private void solosync$tuneSteppedWindow(PositionPath position, float yRot, float xRot, CallbackInfo ci) {
        if (!this.entity.level().isClientSide() || this.entity instanceof LocalPlayer) {
            return;
        }
        if (this.solosync$originalSteps < 0) {
            this.solosync$originalSteps = this.interpolationSteps;
        }
        if (this.solosync$originalSteps == 0) {
            return;
        }
        if (SoloSyncClientRuntime.isZeroTickSyncActive()) {
            int resolved = SoloSyncClientRuntime.resolveClientLerpSteps(
                    this.entity, this.solosync$originalSteps, yRot
            );
            // 中远距 LOD（2 刻或原版周期）与关闭每刻同步时仍需为 26.3 保留 +1 刻防断流缓冲（MC-311974）
            if (!SoloSyncClientRuntime.isEntityInNearSyncLod(this.entity)
                    && SoloSyncConfig.get().fix263StepInterpolationStutter) {
                this.interpolationSteps = Math.max(1, resolved) + 1;
            } else {
                this.interpolationSteps = resolved;
            }
            return;
        }
        // 非单人每刻同步下，为 26.3 原版仅等于 updateInterval 的插值窗口补充 1 刻防断流缓冲（MC-311974）
        if (SoloSyncConfig.get().fix263StepInterpolationStutter) {
            int baseInterval = Math.max(1, this.solosync$originalSteps);
            this.interpolationSteps = baseInterval + 1;
            return;
        }
        this.interpolationSteps = this.solosync$originalSteps;
    }

    @Inject(method = "doInterpolate", at = @At("HEAD"), cancellable = true)
    private void solosync$advanceBeforeSampling(CallbackInfo ci) {
        if (!SoloSyncConfig.get().fix263StepInterpolationStutter) {
            return;
        }
        if (!(this.interpolationData() instanceof SteppedInterpolationDataAccessor dataAccessor)) {
            return;
        }
        ci.cancel();
        float tick = this.entity.level().getRelativeTickSpeed();
        PositionAndRotation target = dataAccessor.solosync$advanceAndSample(tick, this.interpolationSteps);
        this.entity.setPos(target.position());
        // 与原版 Entity.setRot 保持一致的角度取模归约，防止旋转角无限累加
        this.entity.setYRot(target.yRot() % 360.0F);
        this.entity.setXRot(target.xRot() % 360.0F);
    }
}
