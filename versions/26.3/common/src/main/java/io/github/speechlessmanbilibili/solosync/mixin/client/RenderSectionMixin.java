package io.github.speechlessmanbilibili.solosync.mixin.client;

import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.3 区块段网格上传完成监听 Mixin。
 */
@Mixin(SectionRenderDispatcher.RenderSection.class)
public abstract class RenderSectionMixin {

    @Shadow
    public abstract long getSectionNode();

    @Inject(method = "setSectionMesh", at = @At("TAIL"))
    private void solosync$onSectionMeshUploaded(SectionMesh sectionMesh, CallbackInfoReturnable<SectionMesh> cir) {
        if (sectionMesh instanceof CompiledSectionMesh) {
            long node = this.getSectionNode();
            BlockPos origin = new BlockPos(
                    SectionPos.sectionToBlockCoord(SectionPos.x(node)),
                    SectionPos.sectionToBlockCoord(SectionPos.y(node)),
                    SectionPos.sectionToBlockCoord(SectionPos.z(node))
            );
            SoloSyncClientRuntime.notifySectionUploaded(origin);
        }
    }
}
