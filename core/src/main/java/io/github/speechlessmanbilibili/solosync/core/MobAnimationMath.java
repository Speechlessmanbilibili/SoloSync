/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.core;

/**
 * 生物身体、头部与原版特定实体（恶魂、凋灵、史莱姆与疣猪兽）平滑动画与转向修复数学库。
 * 全部采用纯数值无状态函数设计，便于全版本共用及精确单元测试。
 */
public final class MobAnimationMath {

    /** 身体与头部允许的最大夹角（单位为度），与原版肩颈约束保持一致 */
    public static final float MAX_BODY_HEAD_ANGLE_DIFF = 75.0f;

    /** 认为已经对齐目标角度的极小收敛阈值（单位为度） */
    private static final float SNAP_EPSILON_DEGREES = 0.05f;

    /** 恶魂蓄力标准总刻数（20 刻等于 1 秒） */
    public static final float GHAST_CHARGE_TICKS = 20.0f;

    /** 恶魂释放蓄力后的快速回落速率（每刻减少进度） */
    private static final float GHAST_RELEASE_DECAY_PER_TICK = 0.25f;

    /** 零刻同步下判定服务端发生大角度朝向跳变的阈值（单位为度） */
    public static final float LARGE_YAW_STEP_THRESHOLD_DEGREES = 35.0f;

    /** 史莱姆拉伸分母安全下限，防止极端负挤压值触发除零或负缩放倒置 */
    private static final float MIN_SLIME_STRETCH_DENOM = 0.05f;

    private MobAnimationMath() {
    }

    /**
     * 将任意角度规范至 [-180, 180) 区间，并对非有限浮点值安全回退为 0。
     */
    public static float wrapDegrees(float degrees) {
        if (!Float.isFinite(degrees)) {
            return 0.0f;
        }
        float wrapped = degrees % 360.0f;
        if (wrapped >= 180.0f) {
            wrapped -= 360.0f;
        }
        if (wrapped < -180.0f) {
            wrapped += 360.0f;
        }
        return wrapped;
    }

    /**
     * 按最短路径在两个角度之间进行线性插值。
     */
    public static float rotLerp(float delta, float start, float end) {
        return start + delta * wrapDegrees(end - start);
    }

    /**
     * 生物身体每刻平滑缓动追随目标朝向。
     * 取代原版超过 15 度才生硬跳变的逻辑，每刻均按指数缓动连续逼近，同时保持最大肩颈夹角限制。
     *
     * @param currentBodyYaw 当前身体偏航角
     * @param targetYaw      目标朝向（移动时为移动方向，静止时通常为头部偏航角）
     * @param easeFactor     缓动系数（推荐 0.20～0.35）
     * @param maxHeadDiff    允许与目标朝向保持的最大夹角（通常为 50～75 度，允许 0 表示刚性对齐）
     * @return 更新后的身体偏航角
     */
    public static float stepSmoothBodyYaw(float currentBodyYaw, float targetYaw, float easeFactor, float maxHeadDiff) {
        float clampedEase = Math.max(0.05f, Math.min(1.0f, easeFactor));
        float diff = wrapDegrees(targetYaw - currentBodyYaw);
        if (Math.abs(diff) <= SNAP_EPSILON_DEGREES) {
            return targetYaw;
        }
        float nextBodyYaw = currentBodyYaw + diff * clampedEase;
        float postDiff = wrapDegrees(targetYaw - nextBodyYaw);
        float clampedMaxDiff = Math.max(0.0f, Math.min(120.0f, maxHeadDiff));
        if (postDiff < -clampedMaxDiff) {
            nextBodyYaw = targetYaw + clampedMaxDiff;
        } else if (postDiff > clampedMaxDiff) {
            nextBodyYaw = targetYaw - clampedMaxDiff;
        }
        return nextBodyYaw;
    }

    /**
     * 可选特性：让静止且无主动注视目标的生物偏航角温和贴合身体朝向。
     */
    public static float stepYawFollowBody(float currentYaw, float bodyYaw, float followFactor) {
        float clampedFactor = Math.max(0.02f, Math.min(0.5f, followFactor));
        float diff = wrapDegrees(bodyYaw - currentYaw);
        if (Math.abs(diff) <= SNAP_EPSILON_DEGREES) {
            return bodyYaw;
        }
        return currentYaw + diff * clampedFactor;
    }

    /**
     * 生物头部平滑减速旋转算法（用于 LookControl.rotateTowards）。
     * 当剩余角度大于 slowZoneDegrees 时按原版最大角速度转动，进入减速区后平滑衰减步长以实现自然缓停。
     *
     * @param currentAngle    当前头部角度
     * @param targetAngle     目标注视角度
     * @param maxDelta        单刻允许的最大角速度（单位为度每刻）
     * @param slowZoneDegrees 进入减速区的夹角阈值（单位为度）
     * @return 本刻更新后的头部角度
     */
    public static float stepEasedHeadRotation(float currentAngle, float targetAngle, float maxDelta, float slowZoneDegrees) {
        if (maxDelta <= 0.0f || !Float.isFinite(maxDelta)) {
            return currentAngle;
        }
        float diff = wrapDegrees(targetAngle - currentAngle);
        float absDiff = Math.abs(diff);
        if (absDiff <= SNAP_EPSILON_DEGREES) {
            return targetAngle;
        }

        float safeZone = Math.max(5.0f, slowZoneDegrees);
        float stepMagnitude;
        if (absDiff >= safeZone) {
            stepMagnitude = Math.min(absDiff, maxDelta);
        } else {
            // 在减速区内按缓出比例平滑降速，同时保留最低推进速度防止无限趋近不收敛
            float ratio = absDiff / safeZone;
            float easedFactor = 0.25f + 0.75f * ratio;
            stepMagnitude = Math.min(absDiff, Math.max(SNAP_EPSILON_DEGREES, maxDelta * easedFactor * ratio + absDiff * 0.28f));
            stepMagnitude = Math.min(stepMagnitude, Math.min(absDiff, maxDelta));
        }
        return currentAngle + Math.copySign(stepMagnitude, diff);
    }

    /**
     * 根据单刻旋转变化幅度决定零刻同步模式下的插值步数。
     * 常规小角度同步直接 1 步到位，仅当服务端发生超过 35 度的大步长朝向跳变时平滑使用 2 步，
     * 既避免朝向闪烁又保证必然收敛到服务端真实目标角。
     */
    public static int chooseZeroTickSteps(float currentYaw, float targetYaw) {
        float absDiff = Math.abs(wrapDegrees(targetYaw - currentYaw));
        return absDiff > LARGE_YAW_STEP_THRESHOLD_DEGREES ? 2 : 1;
    }

    /**
     * 推进客户端恶魂蓄力膨胀进度，取值范围 [0.0f, 1.0f]。
     */
    public static float stepGhastCharge(float currentProgress, boolean isCharging) {
        float clamped = Math.max(0.0f, Math.min(1.0f, currentProgress));
        if (isCharging) {
            return Math.min(1.0f, clamped + (1.0f / GHAST_CHARGE_TICKS));
        }
        return Math.max(0.0f, clamped - GHAST_RELEASE_DECAY_PER_TICK);
    }

    /**
     * 计算恶魂蓄力膨胀渲染缩放分量，返回长度为 2 的数组：[scaleXZ, scaleY]。
     *
     * @param interpolatedCharge 按局部刻插值后的蓄力进度 [0, 1]
     * @param style              样式标识，可选 classic_enhanced 或 pulsing
     * @return [水平宽度缩放倍率, 垂直高度缩放倍率]（均相对于原版基准倍率 4.5）
     */
    public static float[] computeGhastScaleFactors(float interpolatedCharge, String style) {
        float charge = Math.max(0.0f, Math.min(1.0f, interpolatedCharge));
        if (charge <= 0.0001f) {
            return new float[]{1.0f, 1.0f};
        }

        if (SoloSyncConstants.GHAST_STYLE_PULSING.equals(style)) {
            // 呼吸脉动风格：带有微幅高频呼吸脉冲的鼓胀形变，临发射前急剧聚气
            float curve = charge * charge;
            float pulse = (float) Math.sin(charge * Math.PI * 4.0) * 0.03f * charge;
            float scaleXZ = 1.0f + 0.18f * curve + pulse;
            float scaleY = 1.0f - 0.14f * curve - pulse * 0.5f;
            return new float[]{scaleXZ, Math.max(0.75f, scaleY)};
        }

        // 经典增强风格（延续 Minecraft 1.2.5 原版缩放机制并平滑化）：
        // 蓄力时沿水平方向鼓胀约 +15%，垂直方向轻微压扁约 -12%，视觉张力饱满且无突变
        float smooth = charge * charge * (3.0f - 2.0f * charge);
        float scaleXZ = 1.0f + 0.15f * smooth;
        float scaleY = 1.0f - 0.12f * smooth;
        return new float[]{scaleXZ, scaleY};
    }

    /**
     * 计算恶魂火球从嘴部前方发射时的世界空间偏移量 [offsetX, offsetY, offsetZ]。
     * 恶魂体高约 4.0 格，其张开的嘴位于模型底部向上约 30% 高度处，向前略微超出碰撞体边缘。
     *
     * @param lookX        单位视线方向 X 分量
     * @param lookY        单位视线方向 Y 分量
     * @param lookZ        单位视线方向 Z 分量
     * @param entityHeight 恶魂实体高度（标准恶魂为 4.0）
     * @return 相对于恶魂脚底中心 (x, y, z) 的偏移向量 [dx, dy, dz]
     */
    public static double[] computeGhastMouthFireballOffset(double lookX, double lookY, double lookZ, double entityHeight) {
        double len = Math.sqrt(lookX * lookX + lookY * lookY + lookZ * lookZ);
        double nx = len > 1.0e-6 ? lookX / len : 0.0;
        double ny = len > 1.0e-6 ? lookY / len : 0.0;
        double nz = len > 1.0e-6 ? lookZ / len : 1.0;

        // 沿视线前推约 2.6 格（刚好在恶魂 2.0 格半径正面嘴唇外部，防止误撞自身）
        double forwardDist = Math.max(1.5, entityHeight * 0.65);
        double mouthBaseY = entityHeight * 0.30;
        return new double[]{
                nx * forwardDist,
                mouthBaseY + ny * (forwardDist * 0.35),
                nz * forwardDist
        };
    }

    /**
     * 修复凋灵追击远距目标时左右反复摇摆的问题（MC-272049）。
     * 基于凋灵到主目标的水平向量计算稳定期望偏航角，并按每刻最大角速度平滑转向，不再受微小横向移动漂移干扰。
     *
     * @param currentYaw     凋灵当前主身偏航角
     * @param targetDx       目标 X 与凋灵 X 之差
     * @param targetDz       目标 Z 与凋灵 Z 之差
     * @param maxTurnPerTick 单刻最大转向角速度（推荐 10.0 度）
     * @return 稳定后的凋灵主身偏航角
     */
    public static float computeStabilizedWitherYaw(float currentYaw, double targetDx, double targetDz, float maxTurnPerTick) {
        double horizSq = targetDx * targetDx + targetDz * targetDz;
        if (horizSq < 1.0e-4) {
            return currentYaw;
        }
        // Minecraft 偏航角定义：atan2(dz, dx) * 180 / PI - 90
        float desiredYaw = (float) (Math.atan2(targetDz, targetDx) * (180.0 / Math.PI)) - 90.0f;
        float diff = wrapDegrees(desiredYaw - currentYaw);
        float limit = Math.max(1.0f, maxTurnPerTick);
        if (diff > limit) {
            diff = limit;
        } else if (diff < -limit) {
            diff = -limit;
        }
        return currentYaw + diff;
    }

    /**
     * 计算凋灵副头相对于插值后身体的弧度偏航角，确保局部刻插值连续且方向正确。
     */
    public static float computeWitherSideHeadRelativeYawRad(float prevHeadYaw, float currHeadYaw,
                                                           float prevBodyYaw, float currBodyYaw,
                                                           float partialTick) {
        float interpHead = rotLerp(partialTick, prevHeadYaw, currHeadYaw);
        float interpBody = rotLerp(partialTick, prevBodyYaw, currBodyYaw);
        float relDegrees = wrapDegrees(interpHead - interpBody);
        return (float) Math.toRadians(relDegrees);
    }

    /**
     * 计算凋灵副头插值后的弧度俯仰角。
     */
    public static float computeWitherSideHeadPitchRad(float prevHeadPitch, float currHeadPitch, float partialTick) {
        float interpPitch = prevHeadPitch + partialTick * (currHeadPitch - prevHeadPitch);
        return (float) Math.toRadians(interpPitch);
    }

    /**
     * 计算史莱姆按局部刻插值后的平滑挤压缩放分量 [scaleXZ, scaleY]。
     * 对局部刻与拉伸分母均施加边界保护，防止极端负挤压值引发除零或倒置。
     *
     * @param prevSquish  上一刻 oSquish 挤压值
     * @param currSquish  当前刻 squish 挤压值
     * @param partialTick 当前帧局部刻 [0, 1]
     * @param slimeSize   史莱姆尺寸等级（通常大于等于 1）
     * @return [水平缩放倍率, 垂直缩放倍率]
     */
    public static float[] computeSlimeSquishScale(float prevSquish, float currSquish, float partialTick, float slimeSize) {
        float safeSize = Math.max(1.0f, slimeSize);
        float safePartial = Math.max(0.0f, Math.min(1.0f, partialTick));
        float interpSquish = prevSquish + safePartial * (currSquish - prevSquish);
        float stretch = interpSquish / (safeSize * 0.5f + 1.0f);
        float denom = Math.max(MIN_SLIME_STRETCH_DENOM, stretch + 1.0f);
        float inv = 1.0f / denom;
        float scaleXZ = inv * safeSize;
        float scaleY = denom * safeSize;
        return new float[]{scaleXZ, scaleY};
    }

    /**
     * 计算疣猪兽与僵尸疣猪兽攻击挑头动画按局部刻平滑插值后的三角波进度因子（MC-177259）。
     * 与原版 HoglinModel 使用的 1.0 - |10 - 2 * ticks| / 10 曲线保持完全同形，
     * 仅将整数剩余刻替换为连续浮点剩余刻 smoothRemaining，消除 20 FPS 顿挫。
     *
     * @param smoothRemainingTicks 连续浮点剩余攻击刻（范围为 0.0～10.0）
     * @return 归一化插值进度因子，范围 [0.0f, 1.0f]
     */
    public static float computeSmoothHoglinHeadbuttFactor(float smoothRemainingTicks) {
        float clamped = Math.max(0.0f, Math.min(10.0f, smoothRemainingTicks));
        return Math.max(0.0f, Math.min(1.0f, 1.0f - Math.abs(10.0f - 2.0f * clamped) / 10.0f));
    }

    /**
     * 触发三角函数查表防溢出保护的参数绝对值阈值（MC-199467 与 MC-245895）。
     * 65536 * 10430.378 约 6.83e8，远低于 32 位 int 上限 2.14e9，常规小角度路径可直接走原版快路径。
     */
    public static final float TRIG_OVERFLOW_GUARD_THRESHOLD = 65536.0F;

    /** 原版 65536 项正弦查表每弧度缩放系数（65536 / (2 * PI)） */
    private static final double SIN_TABLE_SCALE = 65536.0D / (Math.PI * 2.0D);

    /** 超大参数在乘以缩放系数前先对 2 * PI 取余的安全门槛，确保 64 位 long 永不溢出 */
    private static final float TRIG_MODULO_REDUCE_THRESHOLD = 1.0E12F;

    /**
     * 计算 65536 项正弦表在超大有限浮点数下的防溢出索引（范围 0～65535）。
     * 解决原版 1.12.2～1.21.1 中 {@code (int)(value * 10430.378F) & 65535} 超过 Integer.MAX_VALUE 后饱和卡死的问题。
     */
    public static int safeSinTableIndex(float value) {
        double reduced = Math.abs(value) > TRIG_MODULO_REDUCE_THRESHOLD
                ? ((double) value % (Math.PI * 2.0D))
                : (double) value;
        return (int) ((long) (reduced * SIN_TABLE_SCALE) & 65535L);
    }

    /**
     * 计算 65536 项余弦表在超大有限浮点数下的防溢出索引（范围 0～65535）。
     */
    public static int safeCosTableIndex(float value) {
        double reduced = Math.abs(value) > TRIG_MODULO_REDUCE_THRESHOLD
                ? ((double) value % (Math.PI * 2.0D))
                : (double) value;
        return (int) (((long) (reduced * SIN_TABLE_SCALE) + 16384L) & 65535L);
    }

    /**
     * 将角度限制在指定对称闭区间 [-limitDegrees, +limitDegrees] 内。
     */
    public static float clampRelativeAngle(float angle, float referenceAngle, float limitDegrees) {
        float diff = wrapDegrees(angle - referenceAngle);
        float limit = Math.abs(limitDegrees);
        float clamped = Math.max(-limit, Math.min(limit, diff));
        return referenceAngle + clamped;
    }

    /** 山羊冲撞低头总刻数（原版 Goat.lowerHeadTick 上限为 20 刻） */
    private static final float GOAT_RAMMING_MAX_TICKS = 20.0f;

    /** 成年山羊冲撞最大低头俯角（单位为度，原版为 30 度） */
    public static final float GOAT_RAMMING_MAX_DEGREES = 30.0f;

    /** 26.x 幼年山羊冲撞最大低头俯角（单位为度，原版为 52.5 度） */
    public static final float GOAT_RAMMING_BABY_MAX_DEGREES = 52.5f;

    /**
     * 计算成年山羊冲撞低头动作按局部刻平滑插值后的头部俯仰角（单位为弧度）。
     * 修复原版 Goat.getRammingXHeadRot() 仅以整数 lowerHeadTick 计算导致的 20 FPS 阶梯顿挫。
     */
    public static float computeGoatRammingHeadRotRad(int prevLowerHeadTick, int currLowerHeadTick, float partialTick) {
        return computeGoatRammingHeadRotRad(prevLowerHeadTick, currLowerHeadTick, partialTick, GOAT_RAMMING_MAX_DEGREES);
    }

    /**
     * 计算山羊冲撞低头动作按局部刻平滑插值后的头部俯仰角（单位为弧度），支持区分成年（30 度）与 26.x 幼年（52.5 度）最大低头俯角。
     */
    public static float computeGoatRammingHeadRotRad(int prevLowerHeadTick, int currLowerHeadTick,
                                                     float partialTick, float maxDegrees) {
        float safePartial = Math.max(0.0f, Math.min(1.0f, partialTick));
        float prevClamped = Math.max(0, Math.min(20, prevLowerHeadTick));
        float currClamped = Math.max(0, Math.min(20, currLowerHeadTick));
        float safeMaxDegrees = Float.isFinite(maxDegrees) ? Math.max(0.0f, maxDegrees) : GOAT_RAMMING_MAX_DEGREES;
        float interp = prevClamped + safePartial * (currClamped - prevClamped);
        return (interp / GOAT_RAMMING_MAX_TICKS) * safeMaxDegrees * (float) (Math.PI / 180.0);
    }

    /**
     * 计算恶魂与快乐恶魂飞行控制器（MC-185626）在一个推力周期内的每刻平滑推力分量大小。
     * 将原版每隔 2～6 刻施加一次的大脉冲均摊至周期内每一刻，严格保持单周期总冲量与稳态飞行均速不变。
     *
     * @param totalCycleImpulse 原版单次大脉冲幅值（1.16.5～1.21.1 为 0.1，26.x 为 FLYING_SPEED * 5 / 3）
     * @param cycleTicks        本周期持续刻数（至少为 1，通常为 2～6）
     * @return 每刻施加的平滑推力幅值
     */
    public static double computeSmoothGhastPerTickImpulse(double totalCycleImpulse, int cycleTicks) {
        if (!Double.isFinite(totalCycleImpulse)) {
            return 0.0;
        }
        int safeTicks = Math.max(1, cycleTicks);
        return totalCycleImpulse / (double) safeTicks;
    }

    /**
     * 将 60 FPS 基准下的每帧指数插值系数换算为帧率无关的连续插值系数（用于修复 1.16.5 鞘翅 MC-194080）。
     * 当同一帧内重复渲染（deltaSeconds <= 0）时返回 0.0，避免多通道或阴影渲染重复推进导致翅膀抽搐。
     *
     * @param baseAlphaAt60Fps 60 FPS 下的参考单帧混合比例（如原版鞘翅为 0.1）
     * @param deltaSeconds     距上次渲染流逝的秒数（内部钳制至 [0.0, 0.1] 秒）
     * @return 当前帧应当使用的帧率无关混合比例 [0.0, 1.0]
     */
    public static double computeFramerateIndependentLerpAlpha(double baseAlphaAt60Fps, double deltaSeconds) {
        if (!Double.isFinite(deltaSeconds) || deltaSeconds <= 0.0) {
            return 0.0;
        }
        double safeBase = Math.max(0.0, Math.min(0.999, baseAlphaAt60Fps));
        double clampedDt = Math.min(0.1, deltaSeconds);
        return 1.0 - Math.pow(1.0 - safeBase, clampedDt * 60.0);
    }

    /**
     * 计算展示实体（Display）在当前客户端刻边界处的精确变换插值进度（MC-280245 与 MC-295859）。
     * 取代原版使用上一渲染帧缓存 {@code lastProgress} 的做法，避免帧率波动、掉帧或实体出视锥剔除导致新段变换起点向后回弹。
     *
     * @param currentTickCount 当前客户端实体 tickCount
     * @param startClientTick  上一段变换的起始客户端刻（interpolationStartClientTick）
     * @param durationTicks    上一段变换的总持续刻数（interpolationDuration）
     * @return 当前刻边界处的归一化精确进度 [0.0f, 1.0f]
     */
    public static float computeDisplayExactTickBoundaryProgress(long currentTickCount, long startClientTick,
                                                                int durationTicks) {
        if (durationTicks <= 0 || startClientTick == Long.MIN_VALUE) {
            return 1.0f;
        }
        long elapsed = currentTickCount - startClientTick;
        if (elapsed <= 0L) {
            return 0.0f;
        }
        if (elapsed >= (long) durationTicks) {
            return 1.0f;
        }
        return (float) elapsed / (float) durationTicks;
    }

    /**
     * 计算经验球在熔岩上弹跳时的双端确定性速度分量 [vx, vy, vz]（MC-302022）。
     * 与 Minecraft 26.4 原生修法一致，使用 {@code uuidLeastBits ^ gameTime} 为独立随机器播种，
     * 确保客户端与服务端算出完全相同的弹跳向量，杜绝双端轨迹分叉与瞬移跳回。
     *
     * @param uuidLeastBits 经验球实体 UUID 的低 64 位
     * @param gameTime      当前世界总刻数（Level.getGameTime()）
     * @return [vx, vy, vz] 速度分量数组，其中 vy 恒为 0.2
     */
    public static double[] computeSyncedLavaBounceVelocity(long uuidLeastBits, long gameTime) {
        java.util.Random syncedRandom = new java.util.Random(uuidLeastBits ^ gameTime);
        float vx = (syncedRandom.nextFloat() - syncedRandom.nextFloat()) * 0.2f;
        float vz = (syncedRandom.nextFloat() - syncedRandom.nextFloat()) * 0.2f;
        return new double[]{vx, 0.2, vz};
    }
}
