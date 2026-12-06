package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 区块段网格上传完成监听 Mixin。
 * 当原版区块编译管线完成对应区块段的网格上传并写入 CompiledSection 后，通知下落方块追踪器释放补绘条目。
 */
@Mixin(SectionRenderDispatcher.RenderSection.class)
public abstract class RenderSectionMixin {

    @Shadow
    @Final
    BlockPos.MutableBlockPos origin;

    @Inject(method = "setCompiled", at = @At("TAIL"))
    private void solosync$onSectionCompiled(SectionRenderDispatcher.CompiledSection compiled, CallbackInfo ci) {
        if (compiled != SectionRenderDispatcher.CompiledSection.UNCOMPILED) {
            SoloSyncClientRuntime.notifySectionUploaded(this.origin);
        }
    }
}
