package io.github.speechlessmanbilibili.solosync.core;

/**
 * 单人实体高频同步的距离分级（LOD）与服务端耗时背压策略。
 *
 * <p>默认距离档位：
 * <ul>
 *   <li>近处（默认 48 格以内）：每 1 刻（20 Hz）推送，客户端采用 1 步零刻同步。</li>
 *   <li>中处（默认 48～80 格）：每 2 刻（10 Hz）推送，客户端匹配采用 2 步平滑插值。</li>
 *   <li>远处（默认超过 80 格）：回落至原版同步周期与原版客户端插值步数。</li>
 * </ul>
 * <p>当内置服务端最近单刻耗时超过目标刻长 60% 时自动触发轻负载背压，
 * 临时将近处阈值折半（保底 16 格）并将中处阈值缩至 60%（不低于有效近处阈值），
 * 在重负载农场或刷怪塔场景下保护服务端单刻预算的同时保持玩家身周丝滑同步。
 */
public final class EntitySyncLodPolicy {

    /** 触发背压缩减的服务端单刻耗时占比阈值（超过目标刻长 60%，20 TPS 下即超过 30 ms） */
    public static final double MSPT_BACKPRESSURE_RATIO = 0.60;

    /** 背压生效时近处全频同步半径的保底格数，确保贴身交互始终流畅 */
    public static final long BACKPRESSURE_MIN_NEAR_BLOCKS = 16L;

    private EntitySyncLodPolicy() {
    }

    /**
     * 判断当前内置服务端是否处于高负载背压区间。
     */
    public static boolean isBackpressureActive(long lastServerTickDurationNanos, long targetTickNanos) {
        if (targetTickNanos <= 0L || lastServerTickDurationNanos <= 0L) {
            return false;
        }
        return lastServerTickDurationNanos > (long) (targetTickNanos * MSPT_BACKPRESSURE_RATIO);
    }

    /**
     * 计算当前实际生效的近处（每 1 刻）距离半径（单位为格）。
     */
    public static long effectiveNearBlocks(long configuredNearBlocks, boolean backpressureActive) {
        long clamped = clamp(configuredNearBlocks,
                SoloSyncConstants.MIN_ENTITY_SYNC_LOD_NEAR_BLOCKS,
                SoloSyncConstants.MAX_ENTITY_SYNC_LOD_NEAR_BLOCKS);
        if (!backpressureActive) {
            return clamped;
        }
        return Math.max(BACKPRESSURE_MIN_NEAR_BLOCKS, clamped / 2L);
    }

    /**
     * 计算当前实际生效的中处（每 2 刻）距离半径（单位为格），始终保证不小于有效近处半径。
     */
    public static long effectiveMidBlocks(long configuredNearBlocks, long configuredMidBlocks,
                                          boolean backpressureActive) {
        long effNear = effectiveNearBlocks(configuredNearBlocks, backpressureActive);
        long clampedMid = clamp(configuredMidBlocks,
                SoloSyncConstants.MIN_ENTITY_SYNC_LOD_MID_BLOCKS,
                SoloSyncConstants.MAX_ENTITY_SYNC_LOD_MID_BLOCKS);
        long scaledMid = backpressureActive ? (clampedMid * 3L) / 5L : clampedMid;
        return Math.max(effNear, scaledMid);
    }

    /**
     * 计算服务端某实体当前应使用的同步周期（单位为刻）。
     *
     * @param vanillaInterval      原版实体同步周期（通常为 1、2、3 或更大）
     * @param lodEnabled           是否启用距离分级 LOD
     * @param nearestPlayerDistSq  实体距离最近玩家的平方距离；无玩家或非有限值时按原版周期处理
     * @param nearBlocks           配置的近处（1 刻）距离半径（格）
     * @param midBlocks            配置的中处（2 刻）距离半径（格）
     * @param backpressureActive   服务端是否处于 MSPT 背压状态
     * @return 最终生效的服务端同步周期（始终不大于 vanillaInterval）
     */
    public static int resolveServerInterval(int vanillaInterval,
                                            boolean lodEnabled,
                                            double nearestPlayerDistSq,
                                            long nearBlocks,
                                            long midBlocks,
                                            boolean backpressureActive) {
        if (vanillaInterval <= 1) {
            return vanillaInterval;
        }
        if (!lodEnabled) {
            return 1;
        }
        if (!Double.isFinite(nearestPlayerDistSq) || nearestPlayerDistSq < 0.0) {
            return vanillaInterval;
        }
        long effNear = effectiveNearBlocks(nearBlocks, backpressureActive);
        double nearSq = (double) effNear * (double) effNear;
        if (nearestPlayerDistSq <= nearSq) {
            return 1;
        }
        long effMid = effectiveMidBlocks(nearBlocks, midBlocks, backpressureActive);
        double midSq = (double) effMid * (double) effMid;
        if (nearestPlayerDistSq <= midSq) {
            return Math.min(vanillaInterval, 2);
        }
        return vanillaInterval;
    }

    /**
     * 为客户端实体位姿插值匹配服务端 LOD 同步周期，避免中远距实体因步数过短而“走一停一”抽搐。
     */
    public static int resolveClientLerpSteps(int vanillaSteps,
                                             boolean lodEnabled,
                                             double distToLocalPlayerSq,
                                             long nearBlocks,
                                             long midBlocks,
                                             boolean backpressureActive,
                                             float currentYaw,
                                             float targetYaw) {
        int safeVanilla = Math.max(1, vanillaSteps);
        int effectiveInterval = resolveServerInterval(
                safeVanilla, lodEnabled, distToLocalPlayerSq, nearBlocks, midBlocks, backpressureActive
        );
        if (effectiveInterval <= 1) {
            return MobAnimationMath.chooseZeroTickSteps(currentYaw, targetYaw);
        }
        if (effectiveInterval == 2) {
            return Math.min(safeVanilla, 2);
        }
        return safeVanilla;
    }

    /**
     * 为客户端头部偏航插值匹配服务端 LOD 同步周期。
     */
    public static int resolveClientHeadLerpSteps(int vanillaSteps,
                                                 boolean lodEnabled,
                                                 double distToLocalPlayerSq,
                                                 long nearBlocks,
                                                 long midBlocks,
                                                 boolean backpressureActive) {
        int safeVanilla = Math.max(1, vanillaSteps);
        int effectiveInterval = resolveServerInterval(
                safeVanilla, lodEnabled, distToLocalPlayerSq, nearBlocks, midBlocks, backpressureActive
        );
        if (effectiveInterval <= 1) {
            return 1;
        }
        if (effectiveInterval == 2) {
            return Math.min(safeVanilla, 2);
        }
        return safeVanilla;
    }

    private static long clamp(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }
}
