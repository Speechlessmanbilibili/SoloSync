/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.client;

import com.mojang.blaze3d.matrix.MatrixStack;
import io.github.speechlessmanbilibili.solosync.SoloSyncCommon;
import io.github.speechlessmanbilibili.solosync.access.AbstractArrowGroundAccessor;
import io.github.speechlessmanbilibili.solosync.access.BlockableEventLoopAccessor;
import io.github.speechlessmanbilibili.solosync.access.ConnectionChannelAccessor;
import io.github.speechlessmanbilibili.solosync.access.ServerConnectionListAccessor;
import io.github.speechlessmanbilibili.solosync.core.EntitySyncLodPolicy;
import io.github.speechlessmanbilibili.solosync.core.FallingBlockHoldTracker;
import io.github.speechlessmanbilibili.solosync.core.LocalInputGuard;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import io.netty.channel.Channel;
import io.netty.channel.EventLoop;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.ConcretePowderBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.player.ClientPlayerEntity;
import net.minecraft.client.network.play.ClientPlayNetHandler;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.client.renderer.RenderTypeLookup;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.Pose;
import net.minecraft.entity.item.ExperienceOrbEntity;
import net.minecraft.entity.item.FallingBlockEntity;
import net.minecraft.entity.item.ItemEntity;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.NetworkSystem;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * SoloSync 1.16.5 Forge 客户端运行时协调器。
 * 负责本地回环连接即时排空、零刻同步判定、轻点输入过滤、下落方块网格挂起补绘与物品栏预览状态同步。
 */
public final class SoloSyncClientRuntime {

    /** Sodium、Embeddium 或 Rubidium 渲染器活跃时采用的短兜底等待时间（毫秒），匹配其异步区块重建节奏 */
    private static final long SODIUM_FALLING_BLOCK_HOLD_MS = 65L;

    /** 原版 Entity 共享标志位在 EntityDataManager 中的固定索引编号 */
    private static final int SHARED_FLAGS_DATA_ID = 0;

    /** 纯单人本地 Netty 事件循环空栅栏的安全超时上限（微秒） */
    private static final long NETTY_FENCE_TIMEOUT_MICROS = 1500L;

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
     * 根据单人零刻同步与类型分流/超预算动态距离 LOD 策略，计算客户端实体位姿插值步数。
     */
    public static int resolveClientLerpSteps(Entity entity, int vanillaSteps, float targetYaw) {
        int safeVanilla = Math.max(1, vanillaSteps);
        if (!isZeroTickSyncActive() || entity == null || entity instanceof ClientPlayerEntity) {
            return safeVanilla;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.syncEntityPositionsEveryTick) {
            return safeVanilla;
        }
        if (!cfg.entitySyncLod) {
            return MobAnimationMath.chooseZeroTickSteps(entity.yRot, targetYaw);
        }
        TickLockstepController controller = TickLockstepController.getInstance();
        double distSq = distanceToLocalPlayerSqr(entity);
        return EntitySyncLodPolicy.resolveClientLerpSteps(
                safeVanilla, true, classifyEntityForLod(entity), distSq,
                controller.isBackpressureActive(), controller.getLastTrackedNormalEntityCount(),
                cfg.entitySyncLodDensityBudget, entity.yRot, targetYaw
        );
    }

    /**
     * 根据类型分流与超预算动态距离 LOD 策略，计算客户端头部偏航插值步数。
     */
    public static int resolveClientHeadLerpSteps(Entity entity, int vanillaSteps) {
        int safeVanilla = Math.max(1, vanillaSteps);
        if (!isZeroTickSyncActive() || entity == null || entity instanceof ClientPlayerEntity) {
            return safeVanilla;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.syncEntityPositionsEveryTick) {
            return safeVanilla;
        }
        if (!cfg.entitySyncLod) {
            return 1;
        }
        TickLockstepController controller = TickLockstepController.getInstance();
        double distSq = distanceToLocalPlayerSqr(entity);
        return EntitySyncLodPolicy.resolveClientHeadLerpSteps(
                safeVanilla, true, classifyEntityForLod(entity), distSq,
                controller.isBackpressureActive(), controller.getLastTrackedNormalEntityCount(),
                cfg.entitySyncLodDensityBudget
        );
    }

    private static EntitySyncLodPolicy.EntitySyncCategory classifyEntityForLod(Entity entity) {
        if (entity instanceof ItemEntity || entity instanceof ExperienceOrbEntity) {
            return EntitySyncLodPolicy.EntitySyncCategory.PASSIVE_DEBRIS;
        }
        if (entity instanceof AbstractArrowGroundAccessor
                && ((AbstractArrowGroundAccessor) entity).solosync$isInGround()) {
            return EntitySyncLodPolicy.EntitySyncCategory.STATIC_PROJECTILE;
        }
        return EntitySyncLodPolicy.EntitySyncCategory.NORMAL;
    }

    private static double distanceToLocalPlayerSqr(Entity entity) {
        Minecraft mc = Minecraft.getInstance();
        ClientPlayerEntity player = mc.player;
        if (player == null) {
            return Double.NaN;
        }
        return entity.distanceToSqr(player);
    }

    /**
     * 在单人客户端刻开始前主动排空客户端主线程已投递的入站网络包任务队列（runAllTasks），
     * 不再重复调用 connection.tick()，根除 40Hz 双倍连接滴答污染并保证当刻收包实时生效。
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
        ClientPlayNetHandler listener = mc.getConnection();
        if (listener == null) {
            return;
        }
        NetworkManager connection = listener.getConnection();
        if (connection != null && connection.isMemoryConnection() && connection.isConnected()
                && mc instanceof BlockableEventLoopAccessor) {
            ((BlockableEventLoopAccessor) mc).solosync$runAllTasks();
        }
    }

    /**
     * 在内置服务端完成当前刻后、唤醒客户端前，对本地内存 Netty 双向通道执行轻量事件循环栅栏。
     */
    public static void fenceLocalNettyChannels(MinecraftServer server) {
        if (server == null || !server.isSingleplayer() || server.isPublished()) {
            return;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.tickLockstep && !cfg.zeroTickEntitySync) {
            return;
        }
        NetworkSystem serverConn = server.getConnection();
        if (serverConn instanceof ServerConnectionListAccessor) {
            List<?> rawList = ((ServerConnectionListAccessor) serverConn).solosync$getConnections();
            if (rawList != null) {
                List<Object> snapshot;
                synchronized (rawList) {
                    snapshot = new ArrayList<>(rawList);
                }
                for (Object item : snapshot) {
                    if (item instanceof NetworkManager) {
                        NetworkManager conn = (NetworkManager) item;
                        if (conn.isMemoryConnection() && conn.isConnected()) {
                            fenceConnection(conn);
                        }
                    }
                }
            }
        }
        Minecraft mc = Minecraft.getInstance();
        ClientPlayerEntity player = mc != null ? mc.player : null;
        ClientPlayNetHandler listener = player != null ? player.connection : null;
        NetworkManager clientConn = listener != null ? listener.getConnection() : null;
        if (clientConn != null && clientConn.isMemoryConnection() && clientConn.isConnected()) {
            fenceConnection(clientConn);
        }
    }

    /**
     * 在动态前导引擎唤醒内置服务端前，对客户端侧与服务端 peer 侧本地内存通道做双向轻量 Netty 栅栏，
     * 确保本刻刚发出的 C2S 输入包已完全跨过 LocalEventLoop 投递至服务端入站任务队列，消除多核竞态导致的偶发晚到 1 刻。
     */
    public static void fenceClientToServerChannel() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        ClientPlayNetHandler listener = mc.getConnection();
        NetworkManager clientConn = listener != null ? listener.getConnection() : null;
        if (clientConn != null && clientConn.isMemoryConnection() && clientConn.isConnected()) {
            fenceConnection(clientConn);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null && server.isSingleplayer() && !server.isPublished()) {
            NetworkSystem serverConn = server.getConnection();
            if (serverConn instanceof ServerConnectionListAccessor) {
                List<?> rawList = ((ServerConnectionListAccessor) serverConn).solosync$getConnections();
                if (rawList != null) {
                    List<Object> snapshot;
                    synchronized (rawList) {
                        snapshot = new ArrayList<>(rawList);
                    }
                    for (Object item : snapshot) {
                        if (item instanceof NetworkManager) {
                            NetworkManager conn = (NetworkManager) item;
                            if (conn.isMemoryConnection() && conn.isConnected()) {
                                fenceConnection(conn);
                            }
                        }
                    }
                }
            }
        }
    }

    private static void fenceConnection(NetworkManager connection) {
        if (!(connection instanceof ConnectionChannelAccessor)) {
            return;
        }
        Channel channel = ((ConnectionChannelAccessor) connection).solosync$getChannel();
        if (channel == null || !channel.isOpen()) {
            return;
        }
        EventLoop loop = channel.eventLoop();
        if (loop == null || loop.inEventLoop() || loop.isShuttingDown()) {
            return;
        }
        final CountDownLatch latch = new CountDownLatch(1);
        try {
            loop.execute(latch::countDown);
            latch.await(NETTY_FENCE_TIMEOUT_MICROS, TimeUnit.MICROSECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException ignored) {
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
     * 在写入本地玩家 EntityDataManager 之前，预先过滤服务端滞后回传的潜行、疾跑与普通站立蹲伏姿态回写（MC-248973）。
     */
    @SuppressWarnings("unchecked")
    public static List<EntityDataManager.DataEntry<?>> filterLocalPlayerEntityData(
            ClientPlayerEntity localPlayer, List<EntityDataManager.DataEntry<?>> values) {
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
        List<EntityDataManager.DataEntry<?>> filtered = null;

        for (int i = 0; i < values.size(); i++) {
            EntityDataManager.DataEntry<?> entry = values.get(i);
            Object rawValue = entry.getValue();
            if (entry.getAccessor().getId() == SHARED_FLAGS_DATA_ID && rawValue instanceof Byte) {
                byte serverFlags = (Byte) rawValue;
                byte masked = guard.maskServerSharedFlags(serverFlags, localShift, localSprint, now);
                if (masked != serverFlags) {
                    if (filtered == null) {
                        filtered = new ArrayList<>(values.subList(0, i));
                    }
                    DataParameter<Byte> accessor = (DataParameter<Byte>) entry.getAccessor();
                    filtered.add(new EntityDataManager.DataEntry<>(accessor, masked));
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
    public static void onClientEntityRemoving(ClientWorld level, Entity entity) {
        if (!SoloSyncConfig.get().smoothFallingBlockLanding) {
            return;
        }
        if (!(entity instanceof FallingBlockEntity)) {
            return;
        }
        FallingBlockEntity falling = (FallingBlockEntity) entity;
        BlockState fallingState = falling.getBlockState();
        if (fallingState == null || fallingState.getRenderShape() != BlockRenderType.MODEL) {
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
     * 捕获区块编译任务快照起点时的两阶段单调栅栏序号（零堆分配）。
     */
    public static long captureSectionCompileStartSeq() {
        return FALLING_BLOCK_TRACKER.captureCompileStartSeq();
    }

    /**
     * 当原版区块编译管线完成指定区块段网格上传后调用（兼容无起始序号调用方）。
     */
    public static void notifySectionUploaded(int originX, int originY, int originZ) {
        notifySectionUploaded(originX, originY, originZ, FALLING_BLOCK_TRACKER.captureCompileStartSeq());
    }

    /**
     * 两阶段区块段网格上传完成通知：仅释放着陆序号不晚于编译起始序号的挂起方块。
     */
    public static void notifySectionUploaded(int originX, int originY, int originZ, long compileStartSeq) {
        Minecraft mc = Minecraft.getInstance();
        ClientWorld level = mc.level;
        if (level == null) {
            return;
        }
        String dimId = level.dimension().location().toString();
        FALLING_BLOCK_TRACKER.markSectionUploaded(dimId, originX >> 4, originY >> 4, originZ >> 4, compileStartSeq);
    }

    /**
     * 客户端卸载整个区块列时立即清理该区块内残留的挂起下落方块补绘条目。
     */
    public static void onClientChunkUnloaded(ClientWorld level, int chunkX, int chunkZ) {
        if (level == null || FALLING_BLOCK_TRACKER.getHeldCount() == 0) {
            return;
        }
        String dimId = level.dimension().location().toString();
        FALLING_BLOCK_TRACKER.releaseChunk(dimId, chunkX, chunkZ);
    }

    /**
     * 获取当前挂起等待区块上传的下落方块数量（供 F3 遥测行读取）。
     */
    public static int getHeldFallingBlockCount() {
        return FALLING_BLOCK_TRACKER.getHeldCount();
    }

    /**
     * 在实体渲染完成后补绘仍在等待区块网格上传的着陆下落方块。
     */
    public static void renderHeldFallingBlocks(ClientWorld level, double camX, double camY, double camZ,
                                               MatrixStack poseStack, IRenderTypeBuffer bufferSource) {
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

        BlockRendererDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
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
                        bufferSource.getBuffer(RenderTypeLookup.getMovingBlockRenderType(held.blockState)),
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
        if (worldState.getRenderShape() != BlockRenderType.MODEL) {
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
