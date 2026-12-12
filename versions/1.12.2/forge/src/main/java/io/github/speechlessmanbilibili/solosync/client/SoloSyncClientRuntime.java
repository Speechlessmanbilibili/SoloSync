/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.client;

import io.github.speechlessmanbilibili.solosync.access.EntityArrowGroundAccessor;
import io.github.speechlessmanbilibili.solosync.access.MinecraftScheduledTasksAccessor;
import io.github.speechlessmanbilibili.solosync.access.NetworkSystemAccessor;
import io.github.speechlessmanbilibili.solosync.core.EntitySyncLodPolicy;
import io.github.speechlessmanbilibili.solosync.core.FallingBlockHoldTracker;
import io.github.speechlessmanbilibili.solosync.core.LocalInputGuard;
import io.github.speechlessmanbilibili.solosync.core.MobAnimationMath;
import io.github.speechlessmanbilibili.solosync.core.SoloSyncConfig;
import io.github.speechlessmanbilibili.solosync.core.TickLockstepController;
import io.netty.channel.Channel;
import io.netty.channel.EventLoop;
import net.minecraft.block.BlockConcretePowder;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.init.Blocks;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.NetworkSystem;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * SoloSync 1.12.2 客户端运行时协调器。
 * 负责本地回环连接即时排空、零刻同步判定、轻点输入过滤、下落方块网格挂起补绘与物品栏预览状态同步。
 */
public final class SoloSyncClientRuntime {

    /** 原版 Entity 共享标志位在 EntityDataManager 中的固定索引编号 */
    private static final int SHARED_FLAGS_DATA_ID = 0;

    /** 下落方块着陆采样时自碰撞箱底面向上偏移半格，避免浮点误差误落到下方一格 */
    private static final double FALLING_BLOCK_CENTER_Y_OFFSET = 0.5D;

    /** 纯单人本地 Netty 事件循环空栅栏的安全超时上限（微秒） */
    private static final long NETTY_FENCE_TIMEOUT_MICROS = 1500L;

    private static final FallingBlockHoldTracker<IBlockState> FALLING_BLOCK_TRACKER = new FallingBlockHoldTracker<>();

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
        Minecraft mc = Minecraft.getMinecraft();
        return mc.isSingleplayer()
                && mc.getIntegratedServer() != null
                && !mc.getIntegratedServer().getPublic();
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
        if (!isZeroTickSyncActive() || entity == null || entity instanceof EntityPlayerSP) {
            return safeVanilla;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.syncEntityPositionsEveryTick) {
            return safeVanilla;
        }
        if (!cfg.entitySyncLod) {
            return MobAnimationMath.chooseZeroTickSteps(entity.rotationYaw, targetYaw);
        }
        TickLockstepController controller = TickLockstepController.getInstance();
        double distSq = distanceToLocalPlayerSqr(entity);
        return EntitySyncLodPolicy.resolveClientLerpSteps(
                safeVanilla, true, classifyEntityForLod(entity), distSq,
                controller.isBackpressureActive(), controller.getLastTrackedNormalEntityCount(),
                cfg.entitySyncLodDensityBudget, entity.rotationYaw, targetYaw
        );
    }

    /**
     * 根据类型分流与超预算动态距离 LOD 策略，计算客户端头部偏航插值步数。
     */
    public static int resolveClientHeadLerpSteps(Entity entity, int vanillaSteps) {
        int safeVanilla = Math.max(1, vanillaSteps);
        if (!isZeroTickSyncActive() || entity == null || entity instanceof EntityPlayerSP) {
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
        if (entity instanceof EntityItem || entity instanceof EntityXPOrb) {
            return EntitySyncLodPolicy.EntitySyncCategory.PASSIVE_DEBRIS;
        }
        if (entity instanceof EntityArrowGroundAccessor
                && ((EntityArrowGroundAccessor) entity).solosync$isInGround()) {
            return EntitySyncLodPolicy.EntitySyncCategory.STATIC_PROJECTILE;
        }
        return EntitySyncLodPolicy.EntitySyncCategory.NORMAL;
    }

    private static double distanceToLocalPlayerSqr(Entity entity) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null) {
            return Double.NaN;
        }
        return entity.getDistanceSq(player);
    }

    /**
     * 在单人客户端刻开始前主动排空主线程 scheduledTasks 中的入站网络包回调，
     * 不再重复调用 NetworkManager.processReceivedPackets()，避免 40Hz 双倍网络滴答污染。
     */
    public static void flushLocalLoopbackPackets() {
        if (!isLocalSingleplayer()) {
            return;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.tickLockstep && !cfg.zeroTickEntitySync) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        NetHandlerPlayClient handler = mc.getConnection();
        if (handler == null) {
            return;
        }
        NetworkManager netManager = handler.getNetworkManager();
        if (netManager != null && netManager.isLocalChannel() && netManager.isChannelOpen()
                && mc instanceof MinecraftScheduledTasksAccessor) {
            ((MinecraftScheduledTasksAccessor) mc).solosync$drainScheduledTasks();
        }
    }

    /**
     * 在内置服务端完成当前刻后、唤醒客户端前，对本地内存 Netty 双向通道执行轻量事件循环栅栏。
     */
    public static void fenceLocalNettyChannels(MinecraftServer server) {
        if (!(server instanceof IntegratedServer)) {
            return;
        }
        if (!server.isSinglePlayer() || ((IntegratedServer) server).getPublic()) {
            return;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.tickLockstep && !cfg.zeroTickEntitySync) {
            return;
        }
        NetworkSystem netSystem = server.getNetworkSystem();
        if (netSystem instanceof NetworkSystemAccessor) {
            List<NetworkManager> managers = ((NetworkSystemAccessor) netSystem).solosync$getNetworkManagers();
            if (managers != null) {
                List<NetworkManager> snapshot;
                synchronized (managers) {
                    snapshot = new ArrayList<>(managers);
                }
                for (NetworkManager manager : snapshot) {
                    if (manager != null && manager.isLocalChannel() && manager.isChannelOpen()) {
                        fenceManager(manager);
                    }
                }
            }
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc != null ? mc.player : null;
        NetHandlerPlayClient handler = player != null ? player.connection : null;
        NetworkManager clientManager = handler != null ? handler.getNetworkManager() : null;
        if (clientManager != null && clientManager.isLocalChannel() && clientManager.isChannelOpen()) {
            fenceManager(clientManager);
        }
    }

    /**
     * 在动态前导引擎唤醒内置服务端前，对客户端侧与服务端 peer 侧本地内存通道做双向轻量 Netty 栅栏，
     * 确保本刻刚发出的 C2S 输入包已完全跨过 LocalEventLoop 投递至服务端入站任务队列，消除多核竞态导致的偶发晚到 1 刻。
     */
    public static void fenceClientToServerChannel() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        NetHandlerPlayClient handler = mc.getConnection();
        NetworkManager clientManager = handler != null ? handler.getNetworkManager() : null;
        if (clientManager != null && clientManager.isLocalChannel() && clientManager.isChannelOpen()) {
            fenceManager(clientManager);
        }
        IntegratedServer server = mc.getIntegratedServer();
        if (server != null && server.isSinglePlayer() && !server.getPublic()) {
            NetworkSystem netSystem = server.getNetworkSystem();
            if (netSystem instanceof NetworkSystemAccessor) {
                List<NetworkManager> managers = ((NetworkSystemAccessor) netSystem).solosync$getNetworkManagers();
                if (managers != null) {
                    List<NetworkManager> snapshot;
                    synchronized (managers) {
                        snapshot = new ArrayList<>(managers);
                    }
                    for (NetworkManager manager : snapshot) {
                        if (manager != null && manager.isLocalChannel() && manager.isChannelOpen()) {
                            fenceManager(manager);
                        }
                    }
                }
            }
        }
    }

    private static void fenceManager(NetworkManager manager) {
        Channel channel = manager.channel();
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
     * 退出世界或卸载客户端世界时统一清理全部客户端瞬态状态。
     */
    public static void onClientWorldCleared() {
        inventoryEntityRenderDepth = 0;
        FALLING_BLOCK_TRACKER.clearAll();
        LocalInputGuard.getInstance().reset();
        TickLockstepController.getInstance().endSingleplayerSession();
    }

    /**
     * 在写入本地玩家 EntityDataManager 前，预先过滤服务端滞后回传的潜行与疾跑标志位（MC-248973）。
     */
    @SuppressWarnings("unchecked")
    public static List<EntityDataManager.DataEntry<?>> filterLocalPlayerEntityData(
            EntityPlayerSP localPlayer, List<EntityDataManager.DataEntry<?>> values) {
        if (values == null || values.isEmpty()) {
            return values;
        }
        long now = Minecraft.getSystemTime();
        LocalInputGuard guard = LocalInputGuard.getInstance();
        if (!guard.isShiftProtected(now) && !guard.isSprintProtected(now)) {
            return values;
        }

        boolean localShift = localPlayer.isSneaking();
        boolean localSprint = localPlayer.isSprinting();
        List<EntityDataManager.DataEntry<?>> filtered = null;

        for (int i = 0; i < values.size(); i++) {
            EntityDataManager.DataEntry<?> entry = values.get(i);
            Object rawValue = entry.getValue();
            if (entry.getKey().getId() == SHARED_FLAGS_DATA_ID && rawValue instanceof Byte) {
                byte serverFlags = (Byte) rawValue;
                byte masked = guard.maskServerSharedFlags(serverFlags, localShift, localSprint, now);
                if (masked != serverFlags) {
                    if (filtered == null) {
                        filtered = new ArrayList<>(values.subList(0, i));
                    }
                    DataParameter<Byte> key = (DataParameter<Byte>) entry.getKey();
                    filtered.add(new EntityDataManager.DataEntry<>(key, masked));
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
    public static void onClientEntityRemoving(WorldClient world, Entity entity) {
        if (!SoloSyncConfig.get().smoothFallingBlockLanding) {
            return;
        }
        if (!(entity instanceof EntityFallingBlock)) {
            return;
        }
        EntityFallingBlock falling = (EntityFallingBlock) entity;
        IBlockState fallingState = falling.getBlock();
        if (fallingState == null || fallingState.getRenderType() != EnumBlockRenderType.MODEL) {
            return;
        }
        BlockPos pos = new BlockPos(
                falling.posX,
                falling.getEntityBoundingBox().minY + FALLING_BLOCK_CENTER_Y_OFFSET,
                falling.posZ
        );
        IBlockState worldState = world.getBlockState(pos);
        if (!matchesLandedBlock(fallingState, worldState)) {
            BlockPos below = pos.down();
            IBlockState belowState = world.getBlockState(below);
            if (matchesLandedBlock(fallingState, belowState)) {
                pos = below;
                worldState = belowState;
            } else {
                return;
            }
        }
        String dimId = String.valueOf(world.provider.getDimension());
        FALLING_BLOCK_TRACKER.holdLandedBlock(
                dimId, pos.getX(), pos.getY(), pos.getZ(), worldState, Minecraft.getSystemTime()
        );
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
    public static void notifySectionUploaded(BlockPos sectionOrigin) {
        notifySectionUploaded(sectionOrigin, FALLING_BLOCK_TRACKER.captureCompileStartSeq());
    }

    /**
     * 两阶段区块段网格上传完成通知：仅释放着陆序号不晚于编译起始序号的挂起方块。
     */
    public static void notifySectionUploaded(BlockPos sectionOrigin, long compileStartSeq) {
        Minecraft mc = Minecraft.getMinecraft();
        WorldClient world = mc.world;
        if (world == null || sectionOrigin == null) {
            return;
        }
        String dimId = String.valueOf(world.provider.getDimension());
        FALLING_BLOCK_TRACKER.markSectionUploaded(
                dimId,
                sectionOrigin.getX() >> 4,
                sectionOrigin.getY() >> 4,
                sectionOrigin.getZ() >> 4,
                compileStartSeq
        );
    }

    /**
     * 客户端卸载整个区块列时立即清理该区块内残留的挂起下落方块补绘条目。
     */
    public static void onClientChunkUnloaded(WorldClient world, int chunkX, int chunkZ) {
        if (world == null || FALLING_BLOCK_TRACKER.getHeldCount() == 0) {
            return;
        }
        String dimId = String.valueOf(world.provider.getDimension());
        FALLING_BLOCK_TRACKER.releaseChunk(dimId, chunkX, chunkZ);
    }

    /**
     * 获取当前挂起等待区块上传的下落方块数量（供 F3 遥测行读取）。
     */
    public static int getHeldFallingBlockCount() {
        return FALLING_BLOCK_TRACKER.getHeldCount();
    }

    /**
     * 在实体渲染主阶段末段、光照贴图关闭前补绘仍在等待区块网格上传的着陆下落方块。
     * 全程使用 try-finally 守护 GL 矩阵、光照开关与全局 Tessellator 缓冲区，防止任意方块模型异常污染后续帧。
     */
    public static void renderHeldFallingBlocks(WorldClient world, Entity viewEntity, float partialTicks) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        if (!cfg.smoothFallingBlockLanding || FALLING_BLOCK_TRACKER.getHeldCount() == 0 || viewEntity == null) {
            return;
        }
        String dimId = String.valueOf(world.provider.getDimension());
        List<FallingBlockHoldTracker.HeldBlock<IBlockState>> active =
                FALLING_BLOCK_TRACKER.collectActiveAndPrune(dimId, Minecraft.getSystemTime(), cfg.fallingBlockMaxHoldMs);
        if (active.isEmpty()) {
            return;
        }

        double camX = viewEntity.lastTickPosX + (viewEntity.posX - viewEntity.lastTickPosX) * (double) partialTicks;
        double camY = viewEntity.lastTickPosY + (viewEntity.posY - viewEntity.lastTickPosY) * (double) partialTicks;
        double camZ = viewEntity.lastTickPosZ + (viewEntity.posZ - viewEntity.lastTickPosZ) * (double) partialTicks;

        Minecraft mc = Minecraft.getMinecraft();
        BlockRendererDispatcher dispatcher = mc.getBlockRendererDispatcher();
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);

        GlStateManager.pushMatrix();
        GlStateManager.disableLighting();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        boolean startedDrawing = false;
        boolean drawingFinished = false;
        try {
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            startedDrawing = true;
            buffer.setTranslation(-camX, -camY, -camZ);

            for (FallingBlockHoldTracker.HeldBlock<IBlockState> held : active) {
                BlockPos pos = new BlockPos(held.blockX, held.blockY, held.blockZ);
                if (world.getBlockState(pos).getBlock() != held.blockState.getBlock()) {
                    FALLING_BLOCK_TRACKER.releasePosition(held.blockX, held.blockY, held.blockZ);
                    continue;
                }
                dispatcher.getBlockModelRenderer().renderModel(
                        world,
                        dispatcher.getModelForState(held.blockState),
                        held.blockState,
                        pos,
                        buffer,
                        false,
                        MathHelper.getPositionRandom(pos)
                );
            }

            buffer.setTranslation(0.0D, 0.0D, 0.0D);
            drawingFinished = true;
            tessellator.draw();
        } finally {
            if (startedDrawing && !drawingFinished) {
                // 异常中断在 draw() 之前时必须结束构建并重置全局单例 BufferBuilder，防止后续帧抛出 Already building
                buffer.setTranslation(0.0D, 0.0D, 0.0D);
                try {
                    buffer.finishDrawing();
                } catch (IllegalStateException ignored) {
                }
                buffer.reset();
            }
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }
    }

    private static boolean matchesLandedBlock(IBlockState fallingState, IBlockState worldState) {
        if (worldState.getRenderType() != EnumBlockRenderType.MODEL) {
            return false;
        }
        if (worldState.getBlock() == fallingState.getBlock()) {
            return true;
        }
        // 兼容 1.12.2 混凝土粉末入水固化为原版混凝土方块的着陆转化
        return fallingState.getBlock() instanceof BlockConcretePowder
                && worldState.getBlock() == Blocks.CONCRETE;
    }
}
