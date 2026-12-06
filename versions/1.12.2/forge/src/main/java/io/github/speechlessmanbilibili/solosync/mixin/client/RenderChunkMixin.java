package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12.2 区块渲染段编译与网格上传完成通知 Mixin。
 */
@Mixin(RenderChunk.class)
public abstract class RenderChunkMixin {

    @Shadow
    public abstract BlockPos getPosition();

    @Inject(method = "setCompiledChunk", at = @At("TAIL"))
    private void solosync$onChunkMeshUploaded(CompiledChunk compiledChunkIn, CallbackInfo ci) {
        if (compiledChunkIn != null && compiledChunkIn != CompiledChunk.DUMMY) {
            SoloSyncClientRuntime.notifySectionUploaded(this.getPosition());
        }
    }
}
