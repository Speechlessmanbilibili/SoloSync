package io.github.speechlessmanbilibili.solosync.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.speechlessmanbilibili.solosync.client.SoloSyncClientRuntime;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1.2 世界渲染器区块上传监听与下落方块无缝补绘 Mixin。
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {

    @Shadow
    @Nullable
    private ClientLevel level;

    @Inject(method = "addRecentlyCompiledSection", at = @At("TAIL"))
    private void solosync$onSectionMeshUploaded(SectionRenderDispatcher.RenderSection section, CallbackInfo ci) {
        if (section == null) {
            return;
        }
        long node = section.getSectionNode();
        BlockPos origin = new BlockPos(
                SectionPos.sectionToBlockCoord(SectionPos.x(node)),
                SectionPos.sectionToBlockCoord(SectionPos.y(node)),
                SectionPos.sectionToBlockCoord(SectionPos.z(node))
        );
        SoloSyncClientRuntime.notifySectionUploaded(origin);
    }

    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void solosync$submitHeldFallingBlocks(PoseStack poseStack, LevelRenderState levelRenderState,
                                                  SubmitNodeCollector output, CallbackInfo ci) {
        if (this.level == null) {
            return;
        }
        Vec3 camPos = levelRenderState.cameraRenderState.pos;
        SoloSyncClientRuntime.submitHeldFallingBlocks(
                this.level, camPos.x(), camPos.y(), camPos.z(), poseStack, output
        );
    }
}
