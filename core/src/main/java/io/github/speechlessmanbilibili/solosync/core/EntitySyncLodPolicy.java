/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.core;

/**
 * 单人实体高频同步的智能类型分流与超预算动态距离分级（LOD）策略。
 *
 * <p>核心分层原则：
 * <ul>
 *   <li><b>平时常规生物不做固定距离降频</b>：只要全图玩家追踪范围内的常规活跃实体总数未超过密度预算（默认 100 个）
 *       且内置服务端未触发 MSPT 60% 背压，视野内全部常规活跃实体（含远距恶魂、远程射击目标与鞘翅视角地面生物）均跑 1 刻满频。</li>
 *   <li><b>被动碎屑与静止弹射物始终类型分流</b>：掉落物与经验球采用 16 格 2 刻、32 格 4 刻、超出回落原版 20 刻；
 *       已插地静止的箭矢与三叉戟始终沿用原版 20 刻周期，根治水流刷怪塔与密集射箭场景的 20～40 倍无效发包风暴。</li>
 *   <li><b>超载时自动启动距离优先级分层</b>：一旦活跃实体总数超过密度预算或服务端触发 MSPT 背压，
 *       立刻以 48 / 80 格为基准按面积平方根平滑收拢近中距半径（近处保底 12 格、中处保底 24 格），
 *       优先保住玩家身周最近的一批生物跑 1 刻满频，并将更外圈平滑退至 2 刻与原版周期；
 *       客户端插值步数读取完全一致的类别与实时半径，绝不出现中远距实体抽搐。</li>
 * </ul>
 */
public final class EntitySyncLodPolicy {

    /** 触发背压缩减的服务端单刻耗时占比阈值（超过目标刻长 60%，20 TPS 下即超过 30 ms） */
    public static final double MSPT_BACKPRESSURE_RATIO = 0.60;

    /** 统计单人追踪范围内常规活跃实体时的最大空间半径（160 格，覆盖全部原版实体追踪距离） */
    public static final double ACTIVE_COUNT_MAX_RANGE_SQ = 160.0 * 160.0;

    /** 超密度预算启动动态距离分层时的近处（1 刻）基准半径（格） */
    public static final long OVERLOAD_BASE_NEAR_BLOCKS = 48L;

    /** 超密度预算启动动态距离分层时的中处（2 刻）基准半径（格） */
    public static final long OVERLOAD_BASE_MID_BLOCKS = 80L;

    /** MSPT 高负载背压生效时的近处（1 刻）上限半径（格） */
    public static final long BACKPRESSURE_NEAR_BLOCKS = 24L;

    /** MSPT 高负载背压生效时的中处（2 刻）上限半径（格） */
    public static final long BACKPRESSURE_MID_BLOCKS = 48L;

    /** 活跃实体密度预算收缩时近处全频同步半径的保底格数，确保贴身战斗与交互始终流畅 */
    public static final long DENSITY_MIN_NEAR_BLOCKS = 12L;

    /** 活跃实体密度预算收缩时中处半频同步半径的保底格数 */
    public static final long DENSITY_MIN_MID_BLOCKS = 24L;

    /** 被动碎屑实体（掉落物与经验球）2 刻同步基准距离半径（格） */
    public static final long DEBRIS_NEAR_BLOCKS = 16L;

    /** 被动碎屑实体（掉落物与经验球）4 刻同步基准距离半径（格） */
    public static final long DEBRIS_MID_BLOCKS = 32L;

    /** 超载收缩生效时被动碎屑实体 2 刻同步半径保底（格） */
    public static final long DEBRIS_MIN_NEAR_BLOCKS = 8L;

    /** 超载收缩生效时被动碎屑实体 4 刻同步半径保底（格） */
    public static final long DEBRIS_MIN_MID_BLOCKS = 16L;

    /** 参与单人实体 LOD 分流的实体类别 */
    public enum EntitySyncCategory {
        /** 常规活跃实体（生物、载具、飞行弹射物、下落方块等） */
        NORMAL,
        /** 被动碎屑实体（掉落物与经验球），采用 16 格 2 刻、32 格 4 刻的保守加速档位 */
        PASSIVE_DEBRIS,
        /** 已落地静止的弹射物（插地箭矢与三叉戟），直接沿用原版同步周期 */
        STATIC_PROJECTILE
    }

    private EntitySyncLodPolicy() {
    }

    /**
     * 判断当前内置服务端是否处于 MSPT 高负载背压区间。
     */
    public static boolean isBackpressureActive(long lastServerTickDurationNanos, long targetTickNanos) {
        if (targetTickNanos <= 0L || lastServerTickDurationNanos <= 0L) {
            return false;
        }
        return lastServerTickDurationNanos > (long) (targetTickNanos * MSPT_BACKPRESSURE_RATIO);
    }

    /**
     * 判断当前追踪活跃实体总数是否已超过密度预算。
     */
    public static boolean isDensityOverloaded(int activeNormalEntityCount, long densityBudget) {
        long safeBudget = clampBudget(densityBudget);
        return activeNormalEntityCount > safeBudget;
    }

    /**
     * 判断当前是否已进入超载动态距离分层态（超出密度预算或触发 MSPT 背压任一条件满足即生效）。
     */
    public static boolean isDynamicDistanceActive(boolean backpressureActive,
                                                  int activeNormalEntityCount,
                                                  long densityBudget) {
        return backpressureActive || isDensityOverloaded(activeNormalEntityCount, densityBudget);
    }

    /**
     * 计算超载动态距离分层生效时的近处（每 1 刻）有效半径（单位为格）。
     * 未超载时返回 {@code -1L}，表示不施加固定距离降频（常规生物全视距 1 刻满频）。
     */
    public static long effectiveOverloadNearBlocks(boolean backpressureActive,
                                                   int activeNormalEntityCount,
                                                   long densityBudget) {
        long safeBudget = clampBudget(densityBudget);
        boolean densityOver = activeNormalEntityCount > safeBudget;
        if (!backpressureActive && !densityOver) {
            return -1L;
        }
        long near = OVERLOAD_BASE_NEAR_BLOCKS;
        if (densityOver) {
            // 按二维面积守恒（sqrt(预算 / 活跃数)）平滑收拢近处全频半径，防止大型刷怪塔发包呈面积级膨胀
            double scale = Math.sqrt((double) safeBudget / (double) activeNormalEntityCount);
            near = Math.min(near, Math.max(DENSITY_MIN_NEAR_BLOCKS, Math.round(OVERLOAD_BASE_NEAR_BLOCKS * scale)));
        }
        if (backpressureActive) {
            near = Math.min(near, BACKPRESSURE_NEAR_BLOCKS);
        }
        return Math.max(DENSITY_MIN_NEAR_BLOCKS, near);
    }

    /**
     * 计算超载动态距离分层生效时的中处（每 2 刻）有效半径（单位为格），始终保证不小于有效近处半径。
     * 未超载时返回 {@code -1L}。
     */
    public static long effectiveOverloadMidBlocks(boolean backpressureActive,
                                                  int activeNormalEntityCount,
                                                  long densityBudget) {
        long effNear = effectiveOverloadNearBlocks(backpressureActive, activeNormalEntityCount, densityBudget);
        if (effNear < 0L) {
            return -1L;
        }
        long safeBudget = clampBudget(densityBudget);
        boolean densityOver = activeNormalEntityCount > safeBudget;
        long mid = OVERLOAD_BASE_MID_BLOCKS;
        if (densityOver) {
            double scale = Math.sqrt((double) safeBudget / (double) activeNormalEntityCount);
            mid = Math.min(mid, Math.max(DENSITY_MIN_MID_BLOCKS, Math.round(OVERLOAD_BASE_MID_BLOCKS * scale)));
        }
        if (backpressureActive) {
            mid = Math.min(mid, BACKPRESSURE_MID_BLOCKS);
        }
        return Math.max(effNear, mid);
    }

    /**
     * 综合实体类别、追踪活跃实体密度预算、MSPT 背压与玩家距离，计算服务端某实体当前应使用的同步周期（单位为刻）。
     *
     * @param vanillaInterval         原版实体同步周期（通常为 1、2、3、20 或更大）
     * @param lodEnabled              是否启用类型分流与超预算动态距离 LOD
     * @param category                实体同步分流类别（为 null 时按常规活跃实体处理）
     * @param nearestPlayerDistSq     实体距离最近玩家的平方距离；无玩家或非有限值时按原版周期处理
     * @param backpressureActive      服务端是否处于 MSPT 60% 背压状态
     * @param activeNormalEntityCount 上一服务端刻统计到的追踪范围内常规活跃实体总数
     * @param densityBudget           配置的活跃实体密度预算上限
     * @return 最终生效的服务端同步周期（始终不大于 vanillaInterval）
     */
    public static int resolveServerInterval(int vanillaInterval,
                                            boolean lodEnabled,
                                            EntitySyncCategory category,
                                            double nearestPlayerDistSq,
                                            boolean backpressureActive,
                                            int activeNormalEntityCount,
                                            long densityBudget) {
        if (vanillaInterval <= 1) {
            return vanillaInterval;
        }
        if (!lodEnabled) {
            return 1;
        }
        EntitySyncCategory safeCategory = category == null ? EntitySyncCategory.NORMAL : category;
        if (safeCategory == EntitySyncCategory.STATIC_PROJECTILE) {
            return vanillaInterval;
        }
        if (!Double.isFinite(nearestPlayerDistSq) || nearestPlayerDistSq < 0.0) {
            return vanillaInterval;
        }

        long effNear = effectiveOverloadNearBlocks(backpressureActive, activeNormalEntityCount, densityBudget);

        if (safeCategory == EntitySyncCategory.PASSIVE_DEBRIS) {
            // 掉落物与经验球平时走 16 格 2 刻 / 32 格 4 刻，超载时按有效近处半径同比例再收拢
            double shrinkRatio = effNear > 0L
                    ? Math.min(1.0, (double) effNear / (double) OVERLOAD_BASE_NEAR_BLOCKS)
                    : 1.0;
            long debrisNear = Math.max(DEBRIS_MIN_NEAR_BLOCKS, Math.round(DEBRIS_NEAR_BLOCKS * shrinkRatio));
            long debrisMid = Math.max(Math.max(debrisNear, DEBRIS_MIN_MID_BLOCKS), Math.round(DEBRIS_MID_BLOCKS * shrinkRatio));
            if (nearestPlayerDistSq <= (double) debrisNear * (double) debrisNear) {
                return Math.min(vanillaInterval, 2);
            }
            if (nearestPlayerDistSq <= (double) debrisMid * (double) debrisMid) {
                return Math.min(vanillaInterval, 4);
            }
            return vanillaInterval;
        }

        // 常规活跃实体：未超载时全视距 1 刻满频，不再按固定 48/80 格给远距恶魂与远程目标降频
        if (effNear < 0L) {
            return 1;
        }
        if (nearestPlayerDistSq <= (double) effNear * (double) effNear) {
            return 1;
        }
        long effMid = effectiveOverloadMidBlocks(backpressureActive, activeNormalEntityCount, densityBudget);
        if (nearestPlayerDistSq <= (double) effMid * (double) effMid) {
            return Math.min(vanillaInterval, 2);
        }
        return vanillaInterval;
    }

    /**
     * 为客户端实体位姿插值匹配服务端 LOD 同步周期，避免超载外圈生物或被动碎屑实体因步数过短而“走一停一”抽搐。
     */
    public static int resolveClientLerpSteps(int vanillaSteps,
                                             boolean lodEnabled,
                                             EntitySyncCategory category,
                                             double distToLocalPlayerSq,
                                             boolean backpressureActive,
                                             int activeNormalEntityCount,
                                             long densityBudget,
                                             float currentYaw,
                                             float targetYaw) {
        int safeVanilla = Math.max(1, vanillaSteps);
        int effectiveInterval = resolveServerInterval(
                safeVanilla, lodEnabled, category, distToLocalPlayerSq,
                backpressureActive, activeNormalEntityCount, densityBudget
        );
        if (effectiveInterval <= 1) {
            return MobAnimationMath.chooseZeroTickSteps(currentYaw, targetYaw);
        }
        return Math.min(safeVanilla, effectiveInterval);
    }

    /**
     * 为客户端头部偏航插值匹配服务端 LOD 同步周期。
     */
    public static int resolveClientHeadLerpSteps(int vanillaSteps,
                                                 boolean lodEnabled,
                                                 EntitySyncCategory category,
                                                 double distToLocalPlayerSq,
                                                 boolean backpressureActive,
                                                 int activeNormalEntityCount,
                                                 long densityBudget) {
        int safeVanilla = Math.max(1, vanillaSteps);
        int effectiveInterval = resolveServerInterval(
                safeVanilla, lodEnabled, category, distToLocalPlayerSq,
                backpressureActive, activeNormalEntityCount, densityBudget
        );
        if (effectiveInterval <= 1) {
            return 1;
        }
        return Math.min(safeVanilla, effectiveInterval);
    }

    private static long clampBudget(long value) {
        return Math.max(SoloSyncConstants.MIN_ENTITY_SYNC_LOD_DENSITY_BUDGET,
                Math.min(SoloSyncConstants.MAX_ENTITY_SYNC_LOD_DENSITY_BUDGET, value));
    }
}
