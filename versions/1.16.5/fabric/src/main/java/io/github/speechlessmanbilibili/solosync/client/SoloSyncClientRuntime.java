package io.github.speechlessmanbilibili.solosync.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.speechlessmanbilibili.solosync.SoloSyncCommon;
import io.github.speechlessmanbilibili.solosync.core.FallingBlockHoldTracker;
import io.github.speechlessmanbilibili.solosync.core.LocalInputGuard;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * SoloSync 1.16.5 Fabric 客户端运行时协调器。
 * 负责本地回环连接即时排空、零刻同步判定、轻点输入过滤、下落方块网格挂起补绘与物品栏预览状态同步。
 */
public final class SoloSyncClientRuntime {

    /** Sodium 或类似异步渲染器活跃时采用的短兜底等待时间（毫秒），匹配其异步区块重建节奏 */
    private static final long SODIUM_FALLING_BLOCK_HOLD_MS = 65L;

    /** 原版 Entity 共享标志位在 SynchedEntityData 中的固定索引编号 */
    private static final int SHARED_FLAGS_DATA_ID = 0;

    private static final FallingBlockHoldTracker<BlockState> FALLING_BLOCK_TRACKER = new FallingBlockHoldTracker<>();

    /** 当前渲染线程中物品栏 3D 实体预览绘制的嵌套深度，支持异常安全与重入 */
    private static int inventoryEntityRenderDepth = 0;

    private SoloSyncClientRuntime() {
    }

    /**
     * 查询当前是否正处于物品栏 3D 实体预览渲染流程内。
     */
    public static boolean isRenderingInventoryEntity() {
        return inventoryEntityRenderDepth > 0;
    }

    /**
     * 标记进入物品栏 3D 实体预览渲染，需与 {@link #endInventoryEntityRender()} 在 try-finally 中成对调用。
     */
    public static void beginInventoryEntityRender() {
        inventoryEntityRenderDepth++;
    }

    /**
     * 标记退出物品栏 3D 实体预览渲染。
     */
    public static void endInventoryEntityRender() {
        if (inventoryEntityRenderDepth > 0) {
            inventoryEntityRenderDepth--;
        }
    }

    /**
     * 判断当前是否运行在纯本地单人内置服务端环境（未对局域网公开）。
     */
    public static boolean isLocalSingleplayer() {
        Minecraft mc = Minecraft.getInstance();
        return mc.hasSingleplayerServer()
                && mc.getSingleplayerServer() != null
                && !mc.getSingleplayerServer().isPublished();
    }

    /**
     * 判断当前是否应启用零刻实体同步（仅在本地单人且配置开启时生效）。
     */
    public static boolean isZeroTickSyncActive() {
        return SoloSyncConfig.get().zeroTickEntitySync
                && isLocalSingleplayer()
                && TickLockstepController.getInstance().isSingleplayerSessionActive();
    }

    /**
     * 在单人客户端刻开始前主动排空本地内存回环连接中的数据包队列。
     * 确保内置服务端刚发出的实体位移、受伤泛红、音效、击退与挥手包在当刻立即生效，不落后一拍。
     */
    public static void flushLocalLoopbackPackets() {
        if (!isLocalSingleplayer()) {
            return;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.tickLockstep && !cfg.zeroTickEntitySync) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener listener = mc.getConnection();
        if (listener == null) {
            return;
        }
        Connection connection = listener.getConnection();
        if (connection != null && connection.isMemoryConnection() && connection.isConnected()) {
            connection.tick();
        }
    }

    /**
     * 退出世界或切换客户端世界时统一清理全部客户端瞬态状态。
     */
    public static void onClientLevelCleared() {
        inventoryEntityRenderDepth = 0;
        FALLING_BLOCK_TRACKER.clearAll();
        LocalInputGuard.getInstance().reset();
        TickLockstepController.getInstance().endSingleplayerSession();
    }

    /**
     * 在写入本地玩家 SynchedEntityData 之前，预先过滤服务端滞后回传的潜行、疾跑与普通站立蹲伏姿态回写（MC-248973）。
     */
    @SuppressWarnings("unchecked")
    public static List<SynchedEntityData.DataItem<?>> filterLocalPlayerEntityData(
            LocalPlayer localPlayer, List<SynchedEntityData.DataItem<?>> values) {
        if (values == null || values.isEmpty()) {
            return values;
        }
        long now = Util.getMillis();
        LocalInputGuard guard = LocalInputGuard.getInstance();
        boolean shiftProtected = guard.isShiftProtected(now);
        boolean sprintProtected = guard.isSprintProtected(now);
        if (!shiftProtected && !sprintProtected) {
            return values;
        }

        boolean localShift = localPlayer.isShiftKeyDown();
        boolean localSprint = localPlayer.isSprinting();
        Pose localPose = localPlayer.getPose();
        List<SynchedEntityData.DataItem<?>> filtered = null;

        for (int i = 0; i < values.size(); i++) {
            SynchedEntityData.DataItem<?> entry = values.get(i);
            Object rawValue = entry.getValue();
            if (entry.getAccessor().getId() == SHARED_FLAGS_DATA_ID && rawValue instanceof Byte) {
                byte serverFlags = (Byte) rawValue;
                byte masked = guard.maskServerSharedFlags(serverFlags, localShift, localSprint, now);
                if (masked != serverFlags) {
                    if (filtered == null) {
                        filtered = new ArrayList<>(values.subList(0, i));
                    }
                    EntityDataAccessor<Byte> accessor = (EntityDataAccessor<Byte>) entry.getAccessor();
                    filtered.add(new SynchedEntityData.DataItem<>(accessor, masked));
                    continue;
                }
            } else if (shiftProtected && rawValue instanceof Pose) {
                Pose serverPose = (Pose) rawValue;
                boolean bothStandingOrCrouching =
                        (localPose == Pose.STANDING || localPose == Pose.CROUCHING)
                                && (serverPose == Pose.STANDING || serverPose == Pose.CROUCHING);
                if (bothStandingOrCrouching && serverPose != localPose) {
                    if (filtered == null) {
                        filtered = new ArrayList<>(values.subList(0, i));
                    }
                    continue;
                }
            }
            if (filtered != null) {
                filtered.add(entry);
            }
        }
        return filtered != null ? filtered : values;
    }

    /**
     * 在客户端移除实体前检查是否为刚着陆并成功放置为静态方块的下落方块，若是则登记到网格等待队列无缝接力绘制。
     */
    public static void onClientEntityRemoving(ClientLevel level, Entity entity) {
        if (!SoloSyncConfig.get().smoothFallingBlockLanding) {
            return;
        }
        if (!(entity instanceof FallingBlockEntity)) {
            return;
        }
        FallingBlockEntity falling = (FallingBlockEntity) entity;
        BlockState fallingState = falling.getBlockState();
        if (fallingState == null || fallingState.getRenderShape() != RenderShape.MODEL) {
            return;
        }
        BlockPos pos = falling.blockPosition();
        BlockState worldState = level.getBlockState(pos);
        if (!matchesLandedBlock(fallingState, worldState)) {
            BlockPos below = pos.below();
            BlockState belowState = level.getBlockState(below);
            if (matchesLandedBlock(fallingState, belowState)) {
                pos = below;
                worldState = belowState;
            } else {
                return;
            }
        }
        String dimId = level.dimension().location().toString();
        FALLING_BLOCK_TRACKER.holdLandedBlock(dimId, pos.getX(), pos.getY(), pos.getZ(), worldState, Util.getMillis());
    }

    /**
     * 当原版区块编译管线完成指定区块段网格上传后调用。
     */
    public static void notifySectionUploaded(int originX, int originY, int originZ) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        String dimId = level.dimension().location().toString();
        FALLING_BLOCK_TRACKER.markSectionUploaded(dimId, originX >> 4, originY >> 4, originZ >> 4);
    }

    /**
     * 在实体渲染完成后补绘仍在等待区块网格上传的着陆下落方块。
     */
    public static void renderHeldFallingBlocks(ClientLevel level, double camX, double camY, double camZ,
                                               PoseStack poseStack, MultiBufferSource bufferSource) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.smoothFallingBlockLanding || FALLING_BLOCK_TRACKER.getHeldCount() == 0) {
            return;
        }
        String dimId = level.dimension().location().toString();
        boolean sodiumLike = SoloSyncCommon.isModLoaded("sodium")
                || SoloSyncCommon.isModLoaded("embeddium")
                || SoloSyncCommon.isModLoaded("rubidium");
        long maxHoldMs = sodiumLike
                ? Math.min(cfg.fallingBlockMaxHoldMs, SODIUM_FALLING_BLOCK_HOLD_MS)
                : cfg.fallingBlockMaxHoldMs;

        List<FallingBlockHoldTracker.HeldBlock<BlockState>> active =
                FALLING_BLOCK_TRACKER.collectActiveAndPrune(dimId, Util.getMillis(), maxHoldMs);
        if (active.isEmpty()) {
            return;
        }

        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        Random random = new Random();
        for (FallingBlockHoldTracker.HeldBlock<BlockState> held : active) {
            BlockPos pos = new BlockPos(held.blockX, held.blockY, held.blockZ);
            if (level.getBlockState(pos).getBlock() != held.blockState.getBlock()) {
                FALLING_BLOCK_TRACKER.releasePosition(held.blockX, held.blockY, held.blockZ);
                continue;
            }
            poseStack.pushPose();
            try {
                poseStack.translate(held.blockX - camX, held.blockY - camY, held.blockZ - camZ);
                dispatcher.getModelRenderer().tesselateBlock(
                        level,
                        dispatcher.getBlockModel(held.blockState),
                        held.blockState,
                        pos,
                        poseStack,
                        bufferSource.getBuffer(ItemBlockRenderTypes.getMovingBlockRenderType(held.blockState)),
                        false,
                        random,
                        held.blockState.getSeed(pos),
                        OverlayTexture.NO_OVERLAY
                );
            } finally {
                poseStack.popPose();
            }
        }
    }

    private static boolean matchesLandedBlock(BlockState fallingState, BlockState worldState) {
        if (worldState.getRenderShape() != RenderShape.MODEL) {
            return false;
        }
        if (worldState.getBlock() == fallingState.getBlock()) {
            return true;
        }
        // 兼容混凝土粉末入水固化为对应混凝土方块的原版着陆转化
        return fallingState.getBlock() instanceof ConcretePowderBlock
                && worldState.getBlock().getDescriptionId().endsWith("_concrete");
    }
}
