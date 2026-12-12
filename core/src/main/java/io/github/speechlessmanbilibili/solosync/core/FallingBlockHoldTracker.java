/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 下落方块着陆后等待区块网格上传完成的挂起追踪器。
 *
 * <p>当 FallingBlockEntity 落地放置静态方块并被服务端立即移除时，客户端异步区块重建
 * （含原版 SectionRenderDispatcher 与 Sodium 区块编译线程）尚未把新方块上传至 GPU。
 * 本追踪器暂存着陆方块快照并绑定其所属区块段的当前上传版本号，待该区块段网格上传版本号递增
 * 或达到安全超时上限后再自动释放并回收区块段版本号键，实现无缝着陆且内存严格有界。
 *
 * @param <S> 对应 Minecraft 版本的方块状态载荷类型
 */
public final class FallingBlockHoldTracker<S> {

    /** 挂起条目容量上限，防止极端刷沙机场景下内存无界增长 */
    private static final int MAX_HELD_ENTRIES = 512;

    /** 区块段定位键 */
    public static final class SectionKey {
        public final String dimensionId;
        public final int sectionX;
        public final int sectionY;
        public final int sectionZ;

        public SectionKey(String dimensionId, int sectionX, int sectionY, int sectionZ) {
            this.dimensionId = Objects.requireNonNull(dimensionId, "dimensionId");
            this.sectionX = sectionX;
            this.sectionY = sectionY;
            this.sectionZ = sectionZ;
        }

        public static SectionKey fromBlockPos(String dimensionId, int blockX, int blockY, int blockZ) {
            return new SectionKey(dimensionId, blockX >> 4, blockY >> 4, blockZ >> 4);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof SectionKey)) {
                return false;
            }
            SectionKey that = (SectionKey) o;
            return sectionX == that.sectionX
                    && sectionY == that.sectionY
                    && sectionZ == that.sectionZ
                    && dimensionId.equals(that.dimensionId);
        }

        @Override
        public int hashCode() {
            int result = dimensionId.hashCode();
            result = 31 * result + sectionX;
            result = 31 * result + sectionY;
            result = 31 * result + sectionZ;
            return result;
        }
    }

    /** 单个被暂留渲染的下落方块快照 */
    public static final class HeldBlock<S> {
        public final String dimensionId;
        public final int blockX;
        public final int blockY;
        public final int blockZ;
        public final S blockState;
        public final SectionKey sectionKey;
        public final long capturedRevision;
        /** 登记挂起时的单调栅栏序号，用于两阶段编译栅栏屏蔽更早启动的过期重建任务 */
        public final long createdFenceSeq;
        public final long createdAtMillis;

        public HeldBlock(String dimensionId, int blockX, int blockY, int blockZ,
                         S blockState, SectionKey sectionKey, long capturedRevision,
                         long createdFenceSeq, long createdAtMillis) {
            this.dimensionId = dimensionId;
            this.blockX = blockX;
            this.blockY = blockY;
            this.blockZ = blockZ;
            this.blockState = blockState;
            this.sectionKey = sectionKey;
            this.capturedRevision = capturedRevision;
            this.createdFenceSeq = createdFenceSeq;
            this.createdAtMillis = createdAtMillis;
        }
    }

    /** 单调递增两阶段栅栏时钟：每次下落方块落地递增，区块编译任务启动时读取以判定是否必然包含该新方块 */
    private final AtomicLong fenceClock = new AtomicLong(0L);
    /** 仅保存当前存在挂起方块的区块段最新已完成编译起始栅栏序号，随挂起方块清理同步回收以防止内存泄漏 */
    private final Map<SectionKey, AtomicLong> sectionCompletedCompileSeq = new ConcurrentHashMap<>();
    private final Map<Long, HeldBlock<S>> heldByPos = new ConcurrentHashMap<>();
    private volatile String activeDimensionId = null;

    /**
     * 切换维度或退出世界时清空全部挂起方块与版本号记录。
     */
    public void clearAll() {
        heldByPos.clear();
        sectionCompletedCompileSeq.clear();
        activeDimensionId = null;
    }

    /**
     * 在区块编译任务快照世界数据（createCompileTask / makeCompileTaskChunk）起始时刻捕获单调栅栏序号。
     * 零堆分配，仅单次 volatile 读；稍后该任务上传完成时携带此序号即可精准区分过期编译与新编译。
     */
    public long captureCompileStartSeq() {
        return fenceClock.get();
    }

    /**
     * 登记一个刚着陆被移除的下落方块，等待对应区块段下一次网格上传完成后释放。
     */
    public void holdLandedBlock(String dimensionId, int blockX, int blockY, int blockZ, S blockState, long nowMillis) {
        if (dimensionId == null || blockState == null) {
            return;
        }
        if (activeDimensionId != null && !activeDimensionId.equals(dimensionId)) {
            clearAll();
        }
        activeDimensionId = dimensionId;

        if (heldByPos.size() >= MAX_HELD_ENTRIES) {
            prune(dimensionId, nowMillis, SoloSyncConfig.get().fallingBlockMaxHoldMs);
            if (heldByPos.size() >= MAX_HELD_ENTRIES) {
                return;
            }
        }

        long holdSeq = fenceClock.incrementAndGet();
        SectionKey sectionKey = SectionKey.fromBlockPos(dimensionId, blockX, blockY, blockZ);
        AtomicLong completedSeq = sectionCompletedCompileSeq.computeIfAbsent(sectionKey, k -> new AtomicLong(0L));
        long revision = completedSeq.get();
        long posKey = packBlockPos(blockX, blockY, blockZ);
        heldByPos.put(posKey, new HeldBlock<>(
                dimensionId, blockX, blockY, blockZ, blockState, sectionKey, revision, holdSeq, nowMillis
        ));
    }

    /**
     * 兼容无编译起始序号的调用入口：将本次上传视为覆盖当前所有已挂起方块。
     */
    public void markSectionUploaded(String dimensionId, int sectionX, int sectionY, int sectionZ) {
        markSectionUploaded(dimensionId, sectionX, sectionY, sectionZ, fenceClock.get());
    }

    /**
     * 两阶段区块上传通知：仅当该上传所属编译任务在挂起方块着陆之后（{@code compileStartSeq >= createdFenceSeq}）
     * 启动时才释放该方块，防止着陆前早已启动的旧编译任务结束上传时误释新方块造成单帧闪烁。
     * 仅对当前存在挂起方块的区块段更新记录，避免长时间跑图造成映射表无界增长。
     */
    public void markSectionUploaded(String dimensionId, int sectionX, int sectionY, int sectionZ,
                                    long compileStartSeq) {
        if (dimensionId == null || heldByPos.isEmpty() || compileStartSeq <= 0L) {
            return;
        }
        SectionKey key = new SectionKey(dimensionId, sectionX, sectionY, sectionZ);
        sectionCompletedCompileSeq.computeIfPresent(key, (k, seq) -> {
            seq.accumulateAndGet(compileStartSeq, Math::max);
            return seq;
        });
    }

    /**
     * 当客户端卸载整个水平区块列（ClientChunkCache.drop / WorldClient.doPreChunk）时，
     * 立即释放该区块列内所有挂起补绘条目并回收对应区块段键，杜绝卸载后残影滞留。
     */
    public void releaseChunk(String dimensionId, int chunkX, int chunkZ) {
        if (dimensionId == null || heldByPos.isEmpty()) {
            return;
        }
        boolean removedAny = false;
        Iterator<Map.Entry<Long, HeldBlock<S>>> it = heldByPos.entrySet().iterator();
        while (it.hasNext()) {
            HeldBlock<S> item = it.next().getValue();
            if (dimensionId.equals(item.dimensionId)
                    && item.sectionKey.sectionX == chunkX
                    && item.sectionKey.sectionZ == chunkZ) {
                it.remove();
                removedAny = true;
            }
        }
        if (heldByPos.isEmpty()) {
            sectionCompletedCompileSeq.clear();
        } else if (removedAny) {
            pruneOrphanSections();
        }
    }

    /**
     * 当某处方块被挖掉或替换为其他方块时，主动取消该坐标的挂起渲染。
     */
    public void releasePosition(int blockX, int blockY, int blockZ) {
        HeldBlock<S> removed = heldByPos.remove(packBlockPos(blockX, blockY, blockZ));
        if (heldByPos.isEmpty()) {
            sectionCompletedCompileSeq.clear();
        } else if (removed != null) {
            pruneOrphanSections();
        }
    }

    /**
     * 清理已完成网格上传、已超时或不属于当前维度的条目，并返回仍需无缝补绘的方块列表。
     */
    public List<HeldBlock<S>> collectActiveAndPrune(String currentDimensionId, long nowMillis, long maxHoldMs) {
        prune(currentDimensionId, nowMillis, maxHoldMs);
        if (heldByPos.isEmpty()) {
            return Collections.emptyList();
        }
        return new ArrayList<>(heldByPos.values());
    }

    /**
     * 执行清理检查：对应区块段已上传覆盖本方块着陆时刻的新版网格，或超过最大等待时间即移除，并回收不再活跃的区块段键。
     */
    public void prune(String currentDimensionId, long nowMillis, long maxHoldMs) {
        if (heldByPos.isEmpty()) {
            sectionCompletedCompileSeq.clear();
            return;
        }
        long safeMaxHold = Math.max(50L, maxHoldMs);
        boolean removedAny = false;
        Iterator<Map.Entry<Long, HeldBlock<S>>> it = heldByPos.entrySet().iterator();
        while (it.hasNext()) {
            HeldBlock<S> item = it.next().getValue();
            boolean wrongDimension = currentDimensionId != null && !currentDimensionId.equals(item.dimensionId);
            long completedSeq = getSectionRevision(item.sectionKey);
            // 仅判定区块段已完成上传的最大编译起始序号是否覆盖本方块着陆时刻，不依赖旧版 capturedRevision，
            // 避免多线程下“holdSeq 递增后立即被新编译完成推进 completedSeq”导致 capturedRevision == completedSeq 误判卡死
            boolean meshUploaded = completedSeq >= item.createdFenceSeq;
            boolean timedOut = (nowMillis - item.createdAtMillis) >= safeMaxHold;
            if (wrongDimension || meshUploaded || timedOut) {
                it.remove();
                removedAny = true;
            }
        }
        if (heldByPos.isEmpty()) {
            sectionCompletedCompileSeq.clear();
        } else if (removedAny) {
            pruneOrphanSections();
        }
    }

    private void pruneOrphanSections() {
        Set<SectionKey> activeSections = new HashSet<>();
        for (HeldBlock<S> remaining : heldByPos.values()) {
            activeSections.add(remaining.sectionKey);
        }
        sectionCompletedCompileSeq.keySet().retainAll(activeSections);
    }

    public int getHeldCount() {
        return heldByPos.size();
    }

    /** 获取当前正在追踪版本号的活跃区块段数量（用于测试验证内存回收） */
    public int getTrackedSectionCount() {
        return sectionCompletedCompileSeq.size();
    }

    public long getSectionRevision(SectionKey key) {
        AtomicLong rev = sectionCompletedCompileSeq.get(key);
        return rev == null ? 0L : rev.get();
    }

    /**
     * 将三维方块坐标编码为 64 位键值（与 Minecraft BlockPos 位布局兼容：X 26 位、Z 26 位、Y 12 位）。
     */
    public static long packBlockPos(int x, int y, int z) {
        return (((long) x & 0x3FFFFFFL) << 38) | (((long) z & 0x3FFFFFFL) << 12) | ((long) y & 0xFFFL);
    }
}
