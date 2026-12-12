/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SoloSync 核心算法、状态机与配置持久化单元测试。
 */
class SoloSyncCoreTest {

    @BeforeEach
    void resetDefaults() {
        SoloSyncConfig.setForTesting(new SoloSyncConfig());
        TickLockstepController.getInstance().endSingleplayerSession();
    }

    @AfterEach
    void cleanup() {
        TickLockstepController.getInstance().endSingleplayerSession();
        SoloSyncConfig.setForTesting(new SoloSyncConfig());
    }

    @Test
    void configLoadsPersistsBacksUpBrokenAndSanitizes(@TempDir Path tempDir) throws Exception {
        SoloSyncConfig loaded = SoloSyncConfig.load(tempDir);
        assertTrue(loaded.tickLockstep);
        assertTrue(loaded.zeroTickEntitySync);
        Path file = tempDir.resolve(SoloSyncConstants.CONFIG_FILE_NAME);
        assertTrue(Files.isRegularFile(file));
        assertFalse(Files.exists(tempDir.resolve(SoloSyncConstants.CONFIG_FILE_NAME + ".tmp")));

        // 写入超界值和非法样式字符串，验证重新加载时自动清洗
        String invalidJson = "{\n"
                + "  \"lockstepRecoverySeconds\": -5.0,\n"
                + "  \"fallingBlockMaxHoldMs\": 999999,\n"
                + "  \"localInputGuardWindowMs\": 2000,\n"
                + "  \"mobBodyEaseFactor\": 10.0,\n"
                + "  \"ghastSwellStyle\": \"unknown_style\",\n"
                + "  \"zeroTickEntitySync\": false\n"
                + "}\n";
        Files.write(file, invalidJson.getBytes(StandardCharsets.UTF_8));

        SoloSyncConfig reloaded = SoloSyncConfig.load(tempDir);
        assertFalse(reloaded.zeroTickEntitySync);
        assertEquals(0.5, reloaded.lockstepRecoverySeconds, 1e-6);
        assertEquals(2000L, reloaded.fallingBlockMaxHoldMs);
        assertEquals(SoloSyncConstants.MAX_LOCAL_INPUT_GUARD_WINDOW_MS, reloaded.localInputGuardWindowMs);
        assertEquals(1.0f, reloaded.mobBodyEaseFactor, 1e-6f);
        assertEquals(SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED, reloaded.ghastSwellStyle);

        // 验证草稿副本与全局单例隔离，取消修改不污染运行期配置
        SoloSyncConfig draft = reloaded.copy();
        draft.tickLockstep = false;
        draft.localInputGuardWindowMs = 300L;
        assertTrue(reloaded.tickLockstep);
        assertEquals(SoloSyncConstants.MAX_LOCAL_INPUT_GUARD_WINDOW_MS, reloaded.localInputGuardWindowMs);

        // 配置文件损坏时应先备份 .broken 再安全回退默认值
        Files.write(file, "{broken-json".getBytes(StandardCharsets.UTF_8));
        SoloSyncConfig recovered = SoloSyncConfig.load(tempDir);
        assertTrue(recovered.zeroTickEntitySync);
        assertEquals(3.0, recovered.lockstepRecoverySeconds, 1e-6);
        assertTrue(Files.isRegularFile(tempDir.resolve(SoloSyncConstants.CONFIG_FILE_NAME + ".broken")));
    }

    @Test
    void lockstepRequiresFullThreeSecondsStableAndUnlocksOnLag() {
        SoloSyncConfig cfg = new SoloSyncConfig();
        cfg.lowLatencyLeadInput = false;
        SoloSyncConfig.setForTesting(cfg);
        TickLockstepController controller = TickLockstepController.getInstance();
        long tickNanos = SoloSyncConstants.DEFAULT_NANOS_PER_TICK;
        long now = 1_000_000_000L;

        controller.beginSingleplayerSession(now);
        assertFalse(controller.isLocked(), "会话刚启动不应立即上锁，需先满足稳定窗口");

        // 模拟 2.5 秒（50 刻）稳定运行，仍未满 3 秒
        for (int i = 0; i < 50; i++) {
            controller.beforeServerTick(now, tickNanos, false, false);
            controller.afterServerTick(now + 10_000_000L, tickNanos, false);
            controller.afterClientTick();
            now += tickNanos;
        }
        assertFalse(controller.isLocked(), "稳定仅 2.5 秒时不应提前锁定");

        // 再运行 0.6 秒（12 刻），累计达到 3.1 秒，应当进入锁步状态
        for (int i = 0; i < 12; i++) {
            controller.beforeServerTick(now, tickNanos, false, false);
            controller.afterServerTick(now + 10_000_000L, tickNanos, false);
            controller.afterClientTick();
            now += tickNanos;
        }
        assertTrue(controller.isLocked(), "连续稳定超过 3 秒后应激活锁步");
        // 验证单步消费与单帧上限为 1
        controller.beforeServerTick(now, tickNanos, false, false);
        controller.afterServerTick(now + 8_000_000L, tickNanos, false);
        assertEquals(1, controller.adjustClientTickCount(3, false, false));
        long consumedBefore = controller.getConsumedServerTickSeq();
        controller.afterClientTick();
        assertEquals(consumedBefore + 1, controller.getConsumedServerTickSeq());

        // 模拟服务端突发卡顿（单刻耗时 85ms > 50ms * 1.15），应当立刻脱锁
        now += tickNanos;
        controller.beforeServerTick(now, tickNanos, false, false);
        controller.afterServerTick(now + 85_000_000L, tickNanos, false);
        assertFalse(controller.isLocked(), "服务端卡顿时应立即脱锁放行客户端");
        assertEquals(TickLockstepController.ClientTickDecision.PROCEED_FREE,
                controller.beforeClientTick(false, false, false));

        // 恢复后连续稳定 3.1 秒，重新回到锁步
        now += 100_000_000L;
        for (int i = 0; i < 65; i++) {
            controller.beforeServerTick(now, tickNanos, false, false);
            controller.afterServerTick(now + 8_000_000L, tickNanos, false);
            controller.afterClientTick();
            now += tickNanos;
        }
        assertTrue(controller.isLocked(), "卡顿消失并稳定满 3 秒后应自动恢复锁步");
    }

    @Test
    void lockstepRespectsDynamicTickRateAndFreeze() {
        TickLockstepController controller = TickLockstepController.getInstance();
        long fastTickNanos = 25_000_000L; // 40 TPS（例如 /tick rate 40）
        long now = 5_000_000_000L;

        controller.beginSingleplayerSession(now);
        for (int i = 0; i < 130; i++) {
            controller.beforeServerTick(now, fastTickNanos, false, false);
            controller.afterServerTick(now + 6_000_000L, fastTickNanos, false);
            controller.afterClientTick();
            now += fastTickNanos;
        }
        assertEquals(fastTickNanos, controller.getTargetTickNanos());
        assertTrue(controller.isLocked(), "40 TPS 稳定运行 3 秒以上应正常上锁");

        // 40 TPS 下单刻耗时 35ms 超过 25ms * 1.15，应被判定卡顿并脱锁
        controller.beforeServerTick(now, fastTickNanos, false, false);
        controller.afterServerTick(now + 35_000_000L, fastTickNanos, false);
        assertFalse(controller.isLocked(), "高速刻下耗时超过动态阈值应触发脱锁");

        // 冻结状态应直接解除锁步避免阻滞客户端
        now += 50_000_000L;
        controller.beforeServerTick(now, fastTickNanos, true, false);
        controller.afterServerTick(now + 2_000_000L, fastTickNanos, true);
        assertFalse(controller.isLocked());
    }

    @Test
    void lockstepMultithreadedAlternationNeverDeadlocksAndExcludesWaitFromLag() throws Exception {
        SoloSyncConfig cfg = new SoloSyncConfig();
        cfg.lockstepRecoverySeconds = 0.5;
        cfg.lowLatencyLeadInput = false;
        SoloSyncConfig.setForTesting(cfg);

        TickLockstepController controller = TickLockstepController.getInstance();
        long start = System.nanoTime();
        controller.beginSingleplayerSession(start);
        long t = start;
        for (int i = 0; i < 15; i++) {
            controller.beforeServerTick(t, 50_000_000L, false, false);
            controller.afterServerTick(t + 5_000_000L, 50_000_000L, false);
            controller.afterClientTick();
            t += 50_000_000L;
        }
        assertTrue(controller.isLocked());

        int totalTicks = 20;
        AtomicInteger serverCount = new AtomicInteger();
        AtomicInteger clientCount = new AtomicInteger();
        AtomicBoolean failed = new AtomicBoolean(false);
        CountDownLatch done = new CountDownLatch(2);

        Thread serverThread = new Thread(() -> {
            try {
                for (int i = 0; i < totalTicks; i++) {
                    long s = System.nanoTime();
                    controller.beforeServerTick(s, 50_000_000L, false, true);
                    Thread.sleep(2);
                    controller.afterServerTick(System.nanoTime(), 50_000_000L, false);
                    serverCount.incrementAndGet();
                }
            } catch (Throwable ex) {
                failed.set(true);
            } finally {
                done.countDown();
            }
        });

        Thread clientThread = new Thread(() -> {
            try {
                for (int i = 0; i < totalTicks; i++) {
                    controller.beforeClientTick(false, false, true);
                    Thread.sleep(2);
                    controller.afterClientTick();
                    clientCount.incrementAndGet();
                }
            } catch (Throwable ex) {
                failed.set(true);
            } finally {
                done.countDown();
            }
        });

        serverThread.start();
        clientThread.start();
        assertTrue(done.await(5, TimeUnit.SECONDS), "双线程交替锁步不应死锁或超时");
        assertFalse(failed.get());
        assertEquals(totalTicks, serverCount.get());
        assertEquals(totalTicks, clientCount.get());
    }

    @Test
    void partialTickRecomputesAccuratelyAndConservesTime() {
        float updated = PartialTickCalculator.recomputeAfterClientTicks(0.10f, 10.0f, 50.0f);
        assertEquals(0.30f, updated, 1e-4f);

        float clamped = PartialTickCalculator.recomputeAfterClientTicks(0.80f, 40.0f, 50.0f);
        assertTrue(clamped > 0.99f && clamped < 1.0f);

        // 验证严格时间守恒：扣除的整数毫秒与局部刻增量完全匹配，防止长期时钟偏快
        PartialTickCalculator.TimeConservingUpdate update =
                PartialTickCalculator.computeTimeConservingUpdate(0.20f, 3L, 50.0f);
        assertEquals(3L, update.consumedMs);
        assertEquals(0.26f, update.updatedPartial, 1e-6f);

        // 超出单刻上限时仅扣除安全整数毫秒，剩余留给下一帧 advanceTime
        PartialTickCalculator.TimeConservingUpdate capped =
                PartialTickCalculator.computeTimeConservingUpdate(0.90f, 20L, 50.0f);
        assertEquals(4L, capped.consumedMs);
        assertTrue(capped.updatedPartial < 1.0f);

        assertEquals(0.0f, PartialTickCalculator.recomputeAfterClientTicks(Float.NaN, 5.0f, 50.0f));
    }

    @Test
    void mobBodyAndHeadSmoothingEliminatesDeadzoneAndSnapping() {
        // 原版 10 度偏角在 15 度阈值内完全不动，SoloSync 应平滑追随
        float bodyAfter = MobAnimationMath.stepSmoothBodyYaw(0.0f, 10.0f, 0.25f, 75.0f);
        assertEquals(2.5f, bodyAfter, 1e-4f);

        // 跨越 ±180 度边界应走最短弧线
        float wrapped = MobAnimationMath.stepSmoothBodyYaw(175.0f, -175.0f, 0.5f, 75.0f);
        assertEquals(180.0f, wrapped, 1e-4f);

        // 超过 75 度大转角时仍受最大肩颈夹角保护，且 maxHeadDiff 为 0 时支持刚性对齐
        float clampedBody = MobAnimationMath.stepSmoothBodyYaw(0.0f, 150.0f, 0.1f, 75.0f);
        assertTrue(Math.abs(MobAnimationMath.wrapDegrees(150.0f - clampedBody)) <= 75.001f);
        assertEquals(45.0f, MobAnimationMath.stepSmoothBodyYaw(0.0f, 45.0f, 0.25f, 0.0f), 1e-4f);

        // 头部进入减速区后，越接近目标单刻步长越小；maxDelta <= 0 时严格保持原角
        float stepFar = MobAnimationMath.stepEasedHeadRotation(0.0f, 18.0f, 10.0f, 20.0f);
        float stepNear = MobAnimationMath.stepEasedHeadRotation(0.0f, 4.0f, 10.0f, 20.0f);
        assertTrue(stepFar > stepNear && stepNear > 0.0f);
        assertTrue(stepFar <= 10.0f);
        assertEquals(0.0f, MobAnimationMath.stepEasedHeadRotation(0.0f, 0.02f, 0.0f, 20.0f), 1e-6f);

        // 零刻同步步数决策：小转角 1 步直达，大转角 2 步平滑收敛
        assertEquals(1, MobAnimationMath.chooseZeroTickSteps(0.0f, 15.0f));
        assertEquals(2, MobAnimationMath.chooseZeroTickSteps(0.0f, 60.0f));
        assertEquals(0.0f, MobAnimationMath.wrapDegrees(Float.NaN), 1e-6f);
    }

    @Test
    void ghastWitherAndSlimeMathBehavesAsExpected() {
        float p = 0.0f;
        for (int i = 0; i < 20; i++) {
            p = MobAnimationMath.stepGhastCharge(p, true);
        }
        assertEquals(1.0f, p, 1e-5f);

        float[] classic = MobAnimationMath.computeGhastScaleFactors(1.0f, SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED);
        assertTrue(classic[0] > 1.10f, "满蓄力时恶魂应横向膨胀");
        assertTrue(classic[1] < 0.92f, "满蓄力时恶魂应纵向微压扁");

        float[] pulsing = MobAnimationMath.computeGhastScaleFactors(0.75f, SoloSyncConstants.GHAST_STYLE_PULSING);
        assertTrue(pulsing[0] > 1.0f && pulsing[1] < 1.0f);

        double[] mouth = MobAnimationMath.computeGhastMouthFireballOffset(0.0, 0.0, 1.0, 4.0);
        assertTrue(mouth[2] > 2.0, "火球应从恶魂嘴部前方碰撞体之外生成");
        assertTrue(mouth[1] > 0.8 && mouth[1] < 1.6, "火球生成高度应贴近嘴部位置");

        // 凋灵偏航防抖：向 +Z 方向（Minecraft 偏航 0 度）稳定限幅转向
        float witherYaw = MobAnimationMath.computeStabilizedWitherYaw(45.0f, 0.0, 30.0, 10.0f);
        assertEquals(35.0f, witherYaw, 1e-4f);

        // 史莱姆挤压插值平滑过渡，且极端负挤压值不发生除零或负缩放
        float[] startScale = MobAnimationMath.computeSlimeSquishScale(0.0f, -0.5f, 0.0f, 2.0f);
        float[] midScale = MobAnimationMath.computeSlimeSquishScale(0.0f, -0.5f, 0.5f, 2.0f);
        float[] endScale = MobAnimationMath.computeSlimeSquishScale(0.0f, -0.5f, 1.0f, 2.0f);
        assertTrue(midScale[0] > startScale[0] && midScale[0] < endScale[0]);
        assertTrue(midScale[1] < startScale[1] && midScale[1] > endScale[1]);

        float[] extremeScale = MobAnimationMath.computeSlimeSquishScale(-10.0f, -10.0f, 0.5f, 1.0f);
        assertTrue(Float.isFinite(extremeScale[0]) && extremeScale[0] > 0.0f);
        assertTrue(Float.isFinite(extremeScale[1]) && extremeScale[1] > 0.0f);
    }

    @Test
    void fallingBlockHoldTrackerReleasesAndRecyclesSectionKeys() {
        FallingBlockHoldTracker<String> tracker = new FallingBlockHoldTracker<>();
        // 无挂起方块时触发大量区块上传，映射表应严格保持为空（零内存泄漏）
        for (int i = 0; i < 100; i++) {
            tracker.markSectionUploaded("minecraft:overworld", i, 4, -i);
        }
        assertEquals(0, tracker.getTrackedSectionCount());

        tracker.holdLandedBlock("minecraft:overworld", 18, 64, -5, "minecraft:sand", 1000L);
        assertEquals(1, tracker.getHeldCount());
        assertEquals(1, tracker.getTrackedSectionCount());

        List<FallingBlockHoldTracker.HeldBlock<String>> active = tracker.collectActiveAndPrune("minecraft:overworld", 1050L, 250L);
        assertEquals(1, active.size());

        // 对应区块段完成网格上传后立即释放并回收区块段版本号键
        tracker.markSectionUploaded("minecraft:overworld", 1, 4, -1);
        assertTrue(tracker.collectActiveAndPrune("minecraft:overworld", 1060L, 250L).isEmpty());
        assertEquals(0, tracker.getTrackedSectionCount());

        // 若始终未收到上传回调，到达兜底超时也必须安全释放并回收
        tracker.holdLandedBlock("minecraft:overworld", 32, 70, 10, "minecraft:gravel", 2000L);
        assertEquals(1, tracker.collectActiveAndPrune("minecraft:overworld", 2100L, 250L).size());
        assertTrue(tracker.collectActiveAndPrune("minecraft:overworld", 2260L, 250L).isEmpty());
        assertEquals(0, tracker.getTrackedSectionCount());
    }

    @Test
    void extendedMojiraFixesConfigAndMathWorkCorrectly() {
        SoloSyncConfig defaults = new SoloSyncConfig();
        assertTrue(defaults.fixKnockbackSyncDelay);
        assertTrue(defaults.fixRidingCameraLagAndBoatJitter);
        assertTrue(defaults.fix263StepInterpolationStutter);
        assertTrue(defaults.smoothInventoryEntityPreview);
        assertTrue(defaults.fixRapidInputPoseDoubleBounce);
        assertTrue(defaults.fixMovingProjectileClientDeflection);
        assertTrue(defaults.fixScreenRenderPartialTick);
        assertTrue(defaults.smoothHoglinAndShulkerAnimations);
        assertTrue(defaults.fixExperienceOrbJitter);
        assertTrue(defaults.smoothSquidMovement);

        // 疣猪兽攻击挑头三角波插值（MC-177259）
        assertEquals(0.0f, MobAnimationMath.computeSmoothHoglinHeadbuttFactor(10.0f), 1e-4f);
        assertEquals(1.0f, MobAnimationMath.computeSmoothHoglinHeadbuttFactor(5.0f), 1e-4f);
        assertEquals(0.5f, MobAnimationMath.computeSmoothHoglinHeadbuttFactor(7.5f), 1e-4f);
        assertEquals(0.0f, MobAnimationMath.computeSmoothHoglinHeadbuttFactor(0.0f), 1e-4f);

        // 角度对称限幅边界测试
        assertEquals(105.0f, MobAnimationMath.clampRelativeAngle(150.0f, 0.0f, 105.0f), 1e-4f);
        assertEquals(-105.0f, MobAnimationMath.clampRelativeAngle(-160.0f, 0.0f, 105.0f), 1e-4f);
        assertEquals(40.0f, MobAnimationMath.clampRelativeAngle(40.0f, 0.0f, 105.0f), 1e-4f);
        assertEquals(175.0f, MobAnimationMath.wrapDegrees(MobAnimationMath.clampRelativeAngle(-175.0f, 175.0f, 105.0f) - 10.0f), 1e-4f);

        // 本地输入保护窗（MC-248973）：窗口内屏蔽旧潜行位且保留着火等权威位，超时后完全放行服务端权威状态
        LocalInputGuard guard = LocalInputGuard.getInstance();
        guard.reset();
        guard.recordLocalInput(false, false, 1000L);
        guard.recordLocalInput(true, false, 1050L);
        guard.recordLocalInput(false, false, 1080L);
        assertTrue(guard.isShiftProtected(1150L));
        // 服务端同时发来着火（0x01）+ 滞后潜行（0x02）：窗口内保留着火、清除滞后潜行
        assertEquals((byte) 0x01, guard.maskServerSharedFlags((byte) 0x03, false, false, 1150L));
        // 超过 150ms 后不再屏蔽服务端权威标志
        assertFalse(guard.isShiftProtected(1300L));
        assertEquals((byte) 0x03, guard.maskServerSharedFlags((byte) 0x03, false, false, 1300L));

        // 调高保护窗口至 300ms（适配高延迟多人服）后，220ms 处仍保持保护，超过 300ms 后释放
        SoloSyncConfig highLatency = new SoloSyncConfig();
        highLatency.localInputGuardWindowMs = 300L;
        SoloSyncConfig.setForTesting(highLatency);
        assertTrue(guard.isShiftProtected(1300L));
        assertEquals((byte) 0x01, guard.maskServerSharedFlags((byte) 0x03, false, false, 1300L));
        assertFalse(guard.isShiftProtected(1400L));

        // 兼容负数或近零单调时钟（如部分虚拟化平台 System.nanoTime 为负的场景）
        guard.reset();
        guard.recordLocalInput(false, false, -500L);
        guard.recordLocalInput(true, false, -400L);
        assertTrue(guard.isShiftProtected(-300L));
        assertFalse(guard.isShiftProtected(-50L));
        guard.reset();
    }

    @Test
    void lockstepPhaseAlignmentPreventsFalseUnlockAndHandlesLanAndBacklog() {
        SoloSyncConfig cfg = new SoloSyncConfig();
        cfg.lockstepRecoverySeconds = 0.5;
        cfg.lowLatencyLeadInput = false;
        SoloSyncConfig.setForTesting(cfg);

        TickLockstepController controller = TickLockstepController.getInstance();
        long tickNanos = SoloSyncConstants.DEFAULT_NANOS_PER_TICK;
        long now = 2_000_000_000L;
        controller.beginSingleplayerSession(now);
        for (int i = 0; i < 15; i++) {
            controller.beforeServerTick(now, tickNanos, false, false);
            controller.afterServerTick(now + 4_000_000L, tickNanos, false);
            controller.afterClientTick();
            now += tickNanos;
        }
        assertTrue(controller.isLocked());

        // 1. 服务端产出新刻时，即使原版 vanillaTicks 为 0，也应立即消费 1 刻并指令计时器归零对齐
        long serverEnd = now + 4_000_000L;
        controller.beforeServerTick(now, tickNanos, false, false);
        controller.afterServerTick(serverEnd, tickNanos, false);
        TickLockstepController.ClientTickSchedule consume =
                controller.coordinateClientTick(0, false, false, serverEnd + 2_000_000L, false);
        assertEquals(1, consume.tickCount);
        assertEquals(TickLockstepController.TimerPhaseAction.RESET_TO_ZERO, consume.phaseAction);
        controller.afterClientTick();

        // 2. 客户端计时器提前满 1 刻（距上次服务端出刻仅 25ms，未到卡顿阈值），应钳制局部刻至刻尾且绝不误判脱锁
        TickLockstepController.ClientTickSchedule early =
                controller.coordinateClientTick(1, false, false, serverEnd + 25_000_000L, false);
        assertEquals(0, early.tickCount);
        assertEquals(TickLockstepController.TimerPhaseAction.HOLD_AT_END, early.phaseAction);
        assertTrue(controller.isLocked(), "正常相位早到不应误判为服务端卡顿而脱锁");

        // 3. 服务端真实卡死超过 1.45 倍目标刻长（>72.5ms），应立即脱锁并原样放行客户端
        TickLockstepController.ClientTickSchedule stalled =
                controller.coordinateClientTick(1, false, false, serverEnd + 80_000_000L, false);
        assertEquals(1, stalled.tickCount);
        assertEquals(TickLockstepController.TimerPhaseAction.KEEP, stalled.phaseAction);
        assertFalse(controller.isLocked(), "服务端真实超时停滞应立刻脱锁");

        // 4. 恢复稳定重新上锁后，测试客户端长时间停顿积压 >4 刻时的快进重同步
        long resume = serverEnd + 100_000_000L;
        for (int i = 0; i < 15; i++) {
            controller.beforeServerTick(resume, tickNanos, false, false);
            controller.afterServerTick(resume + 3_000_000L, tickNanos, false);
            controller.afterClientTick();
            resume += tickNanos;
        }
        assertTrue(controller.isLocked());
        for (int i = 0; i < 6; i++) {
            controller.beforeServerTick(resume, tickNanos, false, false);
            controller.afterServerTick(resume + 3_000_000L, tickNanos, false);
            resume += tickNanos;
        }
        TickLockstepController.ClientTickSchedule catchup =
                controller.coordinateClientTick(0, false, false, resume, false);
        assertEquals(1, catchup.tickCount);
        assertEquals(TickLockstepController.TimerPhaseAction.RESET_TO_ZERO, catchup.phaseAction);
        controller.afterClientTick();
        assertEquals(controller.getServerTickSeq(), controller.getConsumedServerTickSeq(),
                "积压超过上限时应快进对齐到最新服务端刻");

        // 5. 开启局域网联机后应立即解除锁步且标记非纯单人会话
        controller.setLanPublished(true, resume + 10_000_000L);
        assertFalse(controller.isLocked());
        assertFalse(controller.isSingleplayerSessionActive());
        assertTrue(controller.isLanPublished());
    }

    @Test
    void configSchemaCoversAllConfigFieldsAndBaseI18nFiles() throws Exception {
        Set<String> schemaKeys = new HashSet<>();
        for (SoloSyncConfigSchema.OptionSpec<?> spec : SoloSyncConfigSchema.allOptions()) {
            assertTrue(schemaKeys.add(spec.key), "Schema 配置键不允许重复: " + spec.key);
            assertNotEquals(0, spec.versionMask, "Schema 配置项版本掩码不可为空: " + spec.key);
        }

        // 反射核对 SoloSyncConfig 全部 public 实例字段均已登记到 Schema
        for (Field field : SoloSyncConfig.class.getDeclaredFields()) {
            int mods = field.getModifiers();
            if (Modifier.isPublic(mods) && !Modifier.isStatic(mods)) {
                assertTrue(schemaKeys.contains(field.getName()),
                        "SoloSyncConfig 字段未登记到 SoloSyncConfigSchema: " + field.getName());
            }
        }
        assertEquals(schemaKeys.size(), SoloSyncConfigSchema.allOptions().size());

        // 校验全部 4 个主语言源文件中均存在完整的分类、配置项、tooltip 与枚举选项译文
        Path repoRoot = Paths.get("").toAbsolutePath();
        if (!Files.isDirectory(repoRoot.resolve("i18n"))) {
            repoRoot = repoRoot.getParent();
        }
        Path i18nBase = repoRoot.resolve("i18n").resolve("base");
        assertTrue(Files.isDirectory(i18nBase), "应定位到仓库 i18n/base 目录: " + i18nBase);

        String[] locales = {"en_us.json", "zh_cn.json", "zh_tw.json", "lzh.json"};
        for (String locale : locales) {
            Path file = i18nBase.resolve(locale);
            String jsonText = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(jsonText).getAsJsonObject();
            for (SoloSyncConfigSchema.Category cat : SoloSyncConfigSchema.Category.values()) {
                assertTrue(obj.has("solosync.configuration." + cat.key),
                        locale + " 缺少分组译文: " + cat.key);
                assertTrue(obj.has("solosync.configuration." + cat.key + ".tooltip"),
                        locale + " 缺少分组提示译文: " + cat.key);
            }
            for (SoloSyncConfigSchema.OptionSpec<?> spec : SoloSyncConfigSchema.allOptions()) {
                assertTrue(obj.has("solosync.configuration." + spec.key),
                        locale + " 缺少配置项译文: " + spec.key);
                assertTrue(obj.has("solosync.configuration." + spec.key + ".tooltip"),
                        locale + " 缺少配置项提示译文: " + spec.key);
                if (spec instanceof SoloSyncConfigSchema.ChoiceOption) {
                    SoloSyncConfigSchema.ChoiceOption choice = (SoloSyncConfigSchema.ChoiceOption) spec;
                    for (String val : choice.choices) {
                        assertTrue(obj.has("solosync.configuration." + choice.key + "." + val),
                                locale + " 缺少枚举值译文: " + choice.key + "." + val);
                    }
                }
            }
        }
    }

    @Test
    void nanoPartialTickConservesTimeAndClampsSafely() {
        PartialTickCalculator.NanoTimeConservingUpdate normal =
                PartialTickCalculator.computeTimeConservingUpdateNanos(0.20f, 10_000_000L, 50.0f);
        assertEquals(10_000_000L, normal.consumedNanos);
        assertEquals(0.40f, normal.updatedPartial, 1e-5f);

        // 超过单刻上限时仅消费至 MAX_PARTIAL_TICK 对应的安全纳秒量，剩余保留给下一帧
        PartialTickCalculator.NanoTimeConservingUpdate capped =
                PartialTickCalculator.computeTimeConservingUpdateNanos(0.90f, 20_000_000L, 50.0f);
        assertTrue(capped.consumedNanos > 4_900_000L && capped.consumedNanos < 5_000_000L);
        assertTrue(capped.updatedPartial < 1.0f && capped.updatedPartial > 0.99f);

        assertEquals(0.0f, PartialTickCalculator.clampPartialTick(Float.NaN), 1e-6f);
        assertEquals(0.0f, PartialTickCalculator.clampPartialTick(-0.5f), 1e-6f);
        assertEquals(PartialTickCalculator.MAX_PARTIAL_TICK, PartialTickCalculator.clampPartialTick(1.5f), 1e-6f);
    }

    @Test
    void lockstepPauseUnpauseDoesNotUnlockAndPllProducesContinuousPhase() {
        SoloSyncConfig cfg = new SoloSyncConfig();
        cfg.lockstepRecoverySeconds = 0.5;
        cfg.nanosecondPhaseLockedTimer = true;
        cfg.lowLatencyLeadInput = false;
        SoloSyncConfig.setForTesting(cfg);

        TickLockstepController controller = TickLockstepController.getInstance();
        long tickNanos = SoloSyncConstants.DEFAULT_NANOS_PER_TICK;
        long now = 10_000_000_000L;
        controller.beginSingleplayerSession(now);
        for (int i = 0; i < 15; i++) {
            long waited = controller.beforeServerTick(now, tickNanos, false, false);
            assertEquals(0L, waited);
            controller.afterServerTick(now + 4_000_000L, tickNanos, false);
            controller.afterClientTick();
            now += tickNanos;
        }
        assertTrue(controller.isLocked());

        // 模拟服务端刻执行中途玩家按下 ESC（afterServerTick 在暂停态后完成），取消暂停后仍应保持锁步
        controller.beforeServerTick(now, tickNanos, false, false);
        controller.setPaused(true, now + 1_000_000L);
        controller.afterServerTick(now + 4_000_000L, tickNanos, false);
        long afterPause = now + 5_000_000_000L;
        controller.setPaused(false, afterPause);
        assertTrue(controller.isLocked(), "服务端刻中途按下暂停并恢复后应保持锁步，不应触发 3 秒脱锁窗口");

        // 模拟 144Hz 帧采样：服务端出刻后 3.5ms 消费新刻，锁相目标局部刻应贴近真实相位而非硬归零
        controller.beforeServerTick(afterPause, tickNanos, false, false);
        long serverDone = afterPause + 4_000_000L;
        controller.afterServerTick(serverDone, tickNanos, false);
        TickLockstepController.ClientTickSchedule consume =
                controller.coordinateClientTick(0, false, false, serverDone + 3_500_000L, false);
        assertEquals(1, consume.tickCount);
        assertEquals(TickLockstepController.TimerPhaseAction.RESET_TO_ZERO, consume.phaseAction);
        assertTrue(consume.targetPartialTick > 0.05f && consume.targetPartialTick < 0.25f,
                "连续纳秒锁相目标局部刻应反映真实经过比例，实际=" + consume.targetPartialTick);
        controller.afterClientTick();

        // 客户端计时器提前满刻（距上次服务端仅 30ms）时，HOLD_AT_END 仍应给出合理相位目标而非倒退
        TickLockstepController.ClientTickSchedule early =
                controller.coordinateClientTick(1, false, false, serverDone + 30_000_000L, false);
        assertEquals(0, early.tickCount);
        assertEquals(TickLockstepController.TimerPhaseAction.HOLD_AT_END, early.phaseAction);
        assertTrue(early.targetPartialTick > 0.5f && early.targetPartialTick <= PartialTickCalculator.MAX_PARTIAL_TICK);
        assertTrue(controller.isLocked());

        // 兼容负值单调时钟（部分虚拟化环境 System.nanoTime 可能返回负数）
        controller.endSingleplayerSession();
        long negNow = -50_000_000_000L;
        controller.beginSingleplayerSession(negNow);
        for (int i = 0; i < 15; i++) {
            controller.beforeServerTick(negNow, tickNanos, false, false);
            controller.afterServerTick(negNow + 4_000_000L, tickNanos, false);
            controller.afterClientTick();
            negNow += tickNanos;
        }
        assertTrue(controller.isLocked(), "负值单调时钟下锁步也应正常激活");
        assertTrue(controller.hasServerPhaseAnchor());

        // 验证 FloatOption 转十进制双精度不会引入二进制尾数扩张导致 0.05 被配置下限拒绝
        assertEquals(0.05, SoloSyncConfigSchema.floatToExactDecimalDouble(0.05f), 0.0);
        assertEquals(0.12, SoloSyncConfigSchema.floatToExactDecimalDouble(0.12f), 0.0);
    }

    @Test
    void safeTrigTableIndexPrevents32BitOverflowAtHugeAngles() {
        float[] testAngles = {70_000.0f, 210_000.0f, -512_345.6f, 1.0e11f};
        for (float angle : testAngles) {
            int sinIdx = MobAnimationMath.safeSinTableIndex(angle);
            int cosIdx = MobAnimationMath.safeCosTableIndex(angle);
            assertTrue(sinIdx >= 0 && sinIdx < 65536, "sin 查表索引越界: " + sinIdx);
            assertTrue(cosIdx >= 0 && cosIdx < 65536, "cos 查表索引越界: " + cosIdx);

            double tableSin = Math.sin(sinIdx * (Math.PI * 2.0) / 65536.0);
            double tableCos = Math.sin(cosIdx * (Math.PI * 2.0) / 65536.0);
            assertEquals(Math.sin(angle), tableSin, 2e-3, "大角度 sin 查表精度偏差过大: angle=" + angle);
            assertEquals(Math.cos(angle), tableCos, 2e-3, "大角度 cos 查表精度偏差过大: angle=" + angle);
        }
    }

    @Test
    void entitySyncLodPolicyTypeRoutingDensityBudgetAndBackpressureWorkCorrectly() {
        // 默认配置应开启智能 LOD 与全零阻塞动态前导输入，默认密度预算 100 个，恶魂飞行平滑默认开启
        SoloSyncConfig defaults = new SoloSyncConfig();
        assertTrue(defaults.lowLatencyLeadInput);
        assertTrue(defaults.entitySyncLod);
        assertEquals(100L, defaults.entitySyncLodDensityBudget);
        assertTrue(defaults.smoothGhastFlightAcceleration);
        assertFalse(defaults.showDebugSyncHud);

        // 平时未超预算（活跃生物 60 <= 100 且无 MSPT 背压）：常规生物全视距（含 120 格外恶魂）均为 1 刻满频
        assertFalse(EntitySyncLodPolicy.isDynamicDistanceActive(false, 60, 100L));
        assertEquals(-1L, EntitySyncLodPolicy.effectiveOverloadNearBlocks(false, 60, 100L));
        assertEquals(-1L, EntitySyncLodPolicy.effectiveOverloadMidBlocks(false, 60, 100L));
        assertEquals(1, EntitySyncLodPolicy.resolveServerInterval(
                3, true, EntitySyncLodPolicy.EntitySyncCategory.NORMAL, 120.0 * 120.0, false, 60, 100L));

        // 类型分流始终生效：掉落物与经验球 16 格内 2 刻、16～32 格 4 刻、超出回落原版 20 刻；插地箭矢始终保持原版 20 刻
        assertEquals(2, EntitySyncLodPolicy.resolveServerInterval(
                20, true, EntitySyncLodPolicy.EntitySyncCategory.PASSIVE_DEBRIS, 16.0 * 16.0, false, 60, 100L));
        assertEquals(4, EntitySyncLodPolicy.resolveServerInterval(
                20, true, EntitySyncLodPolicy.EntitySyncCategory.PASSIVE_DEBRIS, 32.0 * 32.0, false, 60, 100L));
        assertEquals(20, EntitySyncLodPolicy.resolveServerInterval(
                20, true, EntitySyncLodPolicy.EntitySyncCategory.PASSIVE_DEBRIS, 33.0 * 33.0, false, 60, 100L));
        assertEquals(20, EntitySyncLodPolicy.resolveServerInterval(
                20, true, EntitySyncLodPolicy.EntitySyncCategory.STATIC_PROJECTILE, 1.0, false, 10, 100L));

        // 1 刻实体绝不被降频；关闭 LOD 时全类别全距离均为 1 刻
        assertEquals(1, EntitySyncLodPolicy.resolveServerInterval(
                1, true, EntitySyncLodPolicy.EntitySyncCategory.NORMAL, 200.0 * 200.0, true, 500, 100L));
        assertEquals(1, EntitySyncLodPolicy.resolveServerInterval(
                20, false, EntitySyncLodPolicy.EntitySyncCategory.PASSIVE_DEBRIS, 200.0 * 200.0, true, 500, 100L));

        // 超出活跃实体密度预算（400 只 > 100 预算 -> sqrt(100/400) = 0.5）：近中距平滑收拢为 24/40 格
        assertTrue(EntitySyncLodPolicy.isDensityOverloaded(400, 100L));
        assertEquals(24L, EntitySyncLodPolicy.effectiveOverloadNearBlocks(false, 400, 100L));
        assertEquals(40L, EntitySyncLodPolicy.effectiveOverloadMidBlocks(false, 400, 100L));
        assertEquals(1, EntitySyncLodPolicy.resolveServerInterval(
                3, true, EntitySyncLodPolicy.EntitySyncCategory.NORMAL, 24.0 * 24.0, false, 400, 100L));
        assertEquals(2, EntitySyncLodPolicy.resolveServerInterval(
                3, true, EntitySyncLodPolicy.EntitySyncCategory.NORMAL, 35.0 * 35.0, false, 400, 100L));
        assertEquals(3, EntitySyncLodPolicy.resolveServerInterval(
                3, true, EntitySyncLodPolicy.EntitySyncCategory.NORMAL, 45.0 * 45.0, false, 400, 100L));
        // 极端密度（3000 只）：近处保底 12 格、中处保底 24 格
        assertEquals(12L, EntitySyncLodPolicy.effectiveOverloadNearBlocks(false, 3000, 100L));
        assertEquals(24L, EntitySyncLodPolicy.effectiveOverloadMidBlocks(false, 3000, 100L));

        // 服务端 MSPT 背压（>60%）：自动启用 24/48 格保护半径；与超密度叠加时取更保守值
        assertFalse(EntitySyncLodPolicy.isBackpressureActive(29_000_000L, 50_000_000L));
        assertTrue(EntitySyncLodPolicy.isBackpressureActive(31_000_000L, 50_000_000L));
        assertEquals(24L, EntitySyncLodPolicy.effectiveOverloadNearBlocks(true, 40, 100L));
        assertEquals(48L, EntitySyncLodPolicy.effectiveOverloadMidBlocks(true, 40, 100L));
        assertEquals(24L, EntitySyncLodPolicy.effectiveOverloadNearBlocks(true, 400, 100L));
        assertEquals(40L, EntitySyncLodPolicy.effectiveOverloadMidBlocks(true, 400, 100L));

        // 客户端插值步数与服务端有效周期精确匹配
        assertEquals(1, EntitySyncLodPolicy.resolveClientLerpSteps(
                3, true, EntitySyncLodPolicy.EntitySyncCategory.NORMAL, 100.0 * 100.0, false, 60, 100L, 0.0f, 5.0f));
        assertEquals(2, EntitySyncLodPolicy.resolveClientLerpSteps(
                3, true, EntitySyncLodPolicy.EntitySyncCategory.NORMAL, 100.0 * 100.0, false, 60, 100L, 0.0f, 60.0f));
        assertEquals(2, EntitySyncLodPolicy.resolveClientLerpSteps(
                3, true, EntitySyncLodPolicy.EntitySyncCategory.NORMAL, 35.0 * 35.0, false, 400, 100L, 0.0f, 5.0f));
        assertEquals(3, EntitySyncLodPolicy.resolveClientLerpSteps(
                3, true, EntitySyncLodPolicy.EntitySyncCategory.NORMAL, 45.0 * 45.0, false, 400, 100L, 0.0f, 5.0f));
        assertEquals(2, EntitySyncLodPolicy.resolveClientHeadLerpSteps(
                3, true, EntitySyncLodPolicy.EntitySyncCategory.NORMAL, 35.0 * 35.0, false, 400, 100L));
        assertEquals(3, EntitySyncLodPolicy.resolveClientHeadLerpSteps(
                3, true, EntitySyncLodPolicy.EntitySyncCategory.NORMAL, 45.0 * 45.0, false, 400, 100L));
    }

    @Test
    void fallingBlockTwoPhaseCompileFenceAndChunkUnloadPreventFlickerAndLeaks() {
        FallingBlockHoldTracker<String> tracker = new FallingBlockHoldTracker<>();

        // 先模拟旧编译任务在沙子落地前启动
        long staleCompileSeq = tracker.captureCompileStartSeq();

        // 沙子落地登记挂起
        tracker.holdLandedBlock("minecraft:overworld", 16, 64, 32, "minecraft:sand", 1000L);
        assertEquals(1, tracker.getHeldCount());

        // 旧编译任务完成上传：因其启动序号早于沙子落地序号，绝不能误释放挂起方块
        tracker.markSectionUploaded("minecraft:overworld", 1, 4, 2, staleCompileSeq);
        assertEquals(1, tracker.collectActiveAndPrune("minecraft:overworld", 1030L, 250L).size());

        // 在沙子落地后启动的新编译任务完成上传：立即释放并回收区块段键
        long freshCompileSeq = tracker.captureCompileStartSeq();
        tracker.markSectionUploaded("minecraft:overworld", 1, 4, 2, freshCompileSeq);
        assertTrue(tracker.collectActiveAndPrune("minecraft:overworld", 1040L, 250L).isEmpty());
        assertEquals(0, tracker.getTrackedSectionCount());

        // 同一区块段先后落地两块沙子：夹在两者间的编译任务仅释放第一块，保留第二块
        tracker.holdLandedBlock("minecraft:overworld", 16, 64, 32, "minecraft:sand", 2000L);
        long midCompileSeq = tracker.captureCompileStartSeq();
        tracker.holdLandedBlock("minecraft:overworld", 16, 65, 32, "minecraft:sand", 2010L);
        tracker.markSectionUploaded("minecraft:overworld", 1, 4, 2, midCompileSeq);
        List<FallingBlockHoldTracker.HeldBlock<String>> remaining =
                tracker.collectActiveAndPrune("minecraft:overworld", 2020L, 250L);
        assertEquals(1, remaining.size());
        assertEquals(65, remaining.get(0).blockY);

        // 客户端卸载对应水平区块 (chunkX=1, chunkZ=2) 时，残留挂起条目与区块段键立即清空
        tracker.holdLandedBlock("minecraft:overworld", 33, 64, 32, "minecraft:gravel", 2030L);
        assertEquals(2, tracker.getHeldCount());
        tracker.releaseChunk("minecraft:overworld", 1, 2);
        assertEquals(1, tracker.getHeldCount());
        assertEquals(1, tracker.getTrackedSectionCount());
        tracker.releaseChunk("minecraft:overworld", 2, 2);
        assertEquals(0, tracker.getHeldCount());
        assertEquals(0, tracker.getTrackedSectionCount());
    }

    @Test
    void lockstepTelemetryAndP1AnimationMathWorkCorrectly() {
        SoloSyncConfig cfg = new SoloSyncConfig();
        cfg.lockstepRecoverySeconds = 0.5;
        SoloSyncConfig.setForTesting(cfg);

        TickLockstepController controller = TickLockstepController.getInstance();
        long tickNanos = SoloSyncConstants.DEFAULT_NANOS_PER_TICK;
        long now = 50_000_000_000L;
        controller.beginSingleplayerSession(now);
        for (int i = 0; i < 15; i++) {
            controller.beforeServerTick(now, tickNanos, false, false);
            controller.afterServerTick(now + 4_000_000L, tickNanos, false);
            controller.afterClientTick();
            now += tickNanos;
        }
        assertTrue(controller.isLocked());
        assertEquals(0L, controller.getUnlockCount());
        assertFalse(controller.isBackpressureActive());

        // 模拟单刻 35ms（>60% 目标刻长，尚未触发 1.15x 脱锁）：应激活背压但保持锁步
        controller.beforeServerTick(now, tickNanos, false, false);
        for (int i = 0; i < 32; i++) {
            controller.recordTrackedNormalEntity();
        }
        controller.afterServerTick(now + 35_000_000L, tickNanos, false);
        assertTrue(controller.isLocked());
        assertTrue(controller.isBackpressureActive());
        assertEquals(32, controller.getLastTrackedNormalEntityCount());
        String bpHud = controller.formatDebugHudLine(3);
        assertTrue(bpHud.contains("LOCKED") && bpHud.contains("(BP") && bpHud.contains("Hold 3"), bpHud);
        controller.afterClientTick();
        now += tickNanos;

        // 模拟单刻 70ms 卡顿：触发脱锁并使 unlockCount 递增为 1，同时清零相位误差遥测
        controller.beforeServerTick(now, tickNanos, false, false);
        controller.afterServerTick(now + 70_000_000L, tickNanos, false);
        assertFalse(controller.isLocked());
        assertEquals(1L, controller.getUnlockCount());
        assertEquals(1L, controller.snapshotTelemetry().unlockCount);
        assertEquals(0L, controller.getLastPhaseErrorNanos());

        // 结束会话后 unlockCount 与相位误差应一并归零，防止残留上一世界计数
        controller.endSingleplayerSession();
        assertEquals(0L, controller.getUnlockCount());
        assertEquals(0L, controller.getLastPhaseErrorNanos());

        // 山羊冲撞低头插值：成年 0->20 刻平滑对应 0°->30° 弧度，26.x 幼年对应 0°->52.5° 弧度
        assertEquals(0.0f, MobAnimationMath.computeGoatRammingHeadRotRad(0, 0, 0.5f), 1e-6f);
        float halfRad = MobAnimationMath.computeGoatRammingHeadRotRad(9, 10, 0.5f);
        assertEquals((9.5f / 20.0f) * 30.0f * (float) (Math.PI / 180.0), halfRad, 1e-6f);
        float fullRad = MobAnimationMath.computeGoatRammingHeadRotRad(20, 20, 1.0f);
        assertEquals(30.0f * (float) (Math.PI / 180.0), fullRad, 1e-6f);
        float babyFullRad = MobAnimationMath.computeGoatRammingHeadRotRad(
                20, 20, 1.0f, MobAnimationMath.GOAT_RAMMING_BABY_MAX_DEGREES
        );
        assertEquals(52.5f * (float) (Math.PI / 180.0), babyFullRad, 1e-6f);

        // 恶魂平滑飞行推力：总冲量严格守恒
        for (int cycle = 1; cycle <= 6; cycle++) {
            double slice = MobAnimationMath.computeSmoothGhastPerTickImpulse(0.1, cycle);
            assertEquals(0.1, slice * cycle, 1e-12);
        }

        // 1.16.5 鞘翅帧率无关插值：60 FPS 精确等于 0.1；240 FPS 连跑 4 帧等价于 60 FPS 1 帧；同帧 dt=0 不推进
        assertEquals(0.0, MobAnimationMath.computeFramerateIndependentLerpAlpha(0.1, 0.0), 1e-12);
        assertEquals(0.1, MobAnimationMath.computeFramerateIndependentLerpAlpha(0.1, 1.0 / 60.0), 1e-9);
        double alpha240 = MobAnimationMath.computeFramerateIndependentLerpAlpha(0.1, 1.0 / 240.0);
        double remainingAfter4Frames = Math.pow(1.0 - alpha240, 4);
        assertEquals(0.9, remainingAfter4Frames, 1e-9);
    }

    @Test
    void zeroWaitDynamicLeadInputEngineAdaptsAndNeverBlocksClient() throws Exception {
        SoloSyncConfig cfg = new SoloSyncConfig();
        cfg.lockstepRecoverySeconds = 0.5;
        assertTrue(cfg.lowLatencyLeadInput, "全零阻塞动态前导离散输入应默认开启");
        SoloSyncConfig.setForTesting(cfg);

        TickLockstepController controller = TickLockstepController.getInstance();
        long tickNanos = SoloSyncConstants.DEFAULT_NANOS_PER_TICK;
        long now = 80_000_000_000L;
        controller.beginSingleplayerSession(now);

        // 模拟稳定热身 12 刻（每刻 3 ms）：按真实客户端主循环依次执行服务端刻、客户端调度与刻后提交，第 11 刻解锁锁步并在周期边界激活前导模式
        for (int i = 0; i < 12; i++) {
            controller.beforeServerTick(now, tickNanos, false, false);
            controller.afterServerTick(now + 3_000_000L, tickNanos, false);
            controller.coordinateClientTick(1, false, false, now + 3_100_000L, false);
            controller.afterClientTick(now + 3_200_000L);
            now += tickNanos;
        }
        assertTrue(controller.isLocked());
        assertTrue(controller.isLeadInputActive(), "锁步稳定后应在周期边界自动激活全零阻塞动态前导引擎");
        assertTrue(controller.formatDebugHudLine(0).contains("LOCKED(LEAD "));

        // 模拟 240 Hz 满帧渲染（1.5 ms 渲染耗时、4.17 ms 帧周期）
        controller.recordClientFrameTiming(1_500_000L, 4_166_667L);
        long anchor = controller.getServerPhaseAnchorNanos();
        long nextTickTarget = anchor + tickNanos;

        // 距下一刻尚远（+20 ms）时不应过早派发前导输入，且帧首返回 keep(0) 绝不提前加速
        assertFalse(controller.shouldDispatchEarlyInput(anchor + 20_000_000L, anchor + 24_166_667L, false, false));
        TickLockstepController.ClientTickSchedule midFrame =
                controller.coordinateClientTick(0, false, false, anchor + 20_000_000L, false);
        assertEquals(0, midFrame.tickCount);

        // 逼近动态前导窗口（距下一刻约 4 ms）：应触发帧尾零阻塞派发并唤醒服务端
        long fireAt = nextTickTarget - 4_000_000L;
        assertTrue(controller.shouldDispatchEarlyInput(fireAt, nextTickTarget, false, false),
                "进入动态前导窗口时应触发零阻塞离散输入派发");
        assertTrue(controller.onEarlyInputDispatchedAndWakeServer(fireAt));
        assertTrue(controller.isLeadServerTickRequested(fireAt), "已派发前导输入后应立即置位服务端无锁唤醒请求");

        // 同周期内重复检查必须返回 false，杜绝双次派发 handleKeybinds
        assertFalse(controller.shouldDispatchEarlyInput(fireAt + 500_000L, nextTickTarget, false, false));

        // 服务端在独立线程提前跑完本刻（耗时 3 ms，在 nextTickTarget 前 1 ms 完成）
        controller.beforeServerTick(fireAt + 100_000L, tickNanos, false, false);
        controller.afterServerTick(fireAt + 3_100_000L, tickNanos, false);

        // 若不锁帧在刻前 1 ms 再渲染一帧且计时器未溢出（vanillaTicks=0）：返回 keep(0) 保住 20.000 TPS 严密节奏
        TickLockstepController.ClientTickSchedule preBoundary =
                controller.coordinateClientTick(0, false, false, nextTickTarget - 1_000_000L, false);
        assertEquals(0, preBoundary.tickCount);
        assertEquals(TickLockstepController.TimerPhaseAction.KEEP, preBoundary.phaseAction);

        // 若客户端计时器在刻前 1 ms 提前溢出绕回 0.0（vanillaTicks=1）：必须返回 HOLD_AT_END 钳制相位，杜绝当帧倒退 50 ms
        TickLockstepController.ClientTickSchedule preBoundaryOverflow =
                controller.coordinateClientTick(1, false, false, nextTickTarget - 1_000_000L, false);
        assertEquals(0, preBoundaryOverflow.tickCount);
        assertEquals(TickLockstepController.TimerPhaseAction.HOLD_AT_END, preBoundaryOverflow.phaseAction);
        assertTrue(preBoundaryOverflow.targetPartialTick >= 0.95f,
                "刻前计时器提前溢出时应钳制局部刻于刻尾而非归零倒退");

        // 到达 50 ms 刻边界：服务端早已就绪，客户端 0 ms 等待直接消费并连续对齐局部刻
        TickLockstepController.ClientTickSchedule onBoundary =
                controller.coordinateClientTick(1, false, false, nextTickTarget + 100_000L, false);
        assertEquals(1, onBoundary.tickCount);
        assertEquals(TickLockstepController.TimerPhaseAction.RESET_TO_ZERO, onBoundary.phaseAction);
        controller.afterClientTick(nextTickTarget + 400_000L);
        assertTrue(controller.formatDebugHudLine(0).contains("100%"));

        // 模拟不锁帧 1000 FPS（expectedNextFrameStart == nowNanos，渲染耗时约 0.8 ms）：在距刻边界仅 ~4.5 ms 处精准触发，绝不阻塞
        for (int f = 0; f < 30; f++) {
            controller.recordClientFrameTiming(800_000L, 1_000_000L);
        }
        long nextTarget2 = nextTickTarget + tickNanos;
        assertFalse(controller.shouldDispatchEarlyInput(nextTarget2 - 12_000_000L, nextTarget2 - 12_000_000L, false, false));
        long fireAt2 = nextTarget2 - 4_000_000L;
        assertTrue(controller.shouldDispatchEarlyInput(fireAt2, fireAt2, false, false),
                "不锁帧高刷（1000 FPS）模式下应在紧贴动态前导窗口处精准触发零阻塞派发");
        assertTrue(controller.onEarlyInputDispatchedAndWakeServer(fireAt2));

        // 模拟服务端突发 14 ms GC 毛刺导致刻边界尚未产出：客户端绝不阻塞，直接 HOLD_AT_END 保持满帧，毛刺结束后下一帧无缝接回
        TickLockstepController.ClientTickSchedule spikeFrame =
                controller.coordinateClientTick(1, false, false, nextTarget2 + 500_000L, false);
        assertEquals(0, spikeFrame.tickCount);
        assertEquals(TickLockstepController.TimerPhaseAction.HOLD_AT_END, spikeFrame.phaseAction);
        assertTrue(controller.isLocked(), "单次 14 ms 毛刺不应误脱锁");

        controller.beforeServerTick(fireAt2 + 100_000L, tickNanos, false, false);
        controller.afterServerTick(nextTarget2 + 10_000_000L, tickNanos, false);
        TickLockstepController.ClientTickSchedule afterSpike =
                controller.coordinateClientTick(0, false, false, nextTarget2 + 11_000_000L, false);
        assertEquals(1, afterSpike.tickCount);
        controller.afterClientTick(nextTarget2 + 11_300_000L);

        // 模拟 240 Hz 满载（渲染 CPU 耗时 3.8 ms、帧周期 4.17 ms、空闲睡眠仅 0.37 ms）：提前两帧零等待无缝派发
        for (int f = 0; f < 40; f++) {
            controller.recordClientFrameTiming(3_800_000L, 4_166_667L);
        }
        long nextTarget3 = nextTarget2 + tickNanos;
        long fullLoadFireAt = nextTarget3 - 8_000_000L;
        assertTrue(controller.shouldDispatchEarlyInput(fullLoadFireAt, fullLoadFireAt + 366_667L, false, false),
                "240 Hz 满载（渲染 3.8 ms）下应自动前移触发帧以零等待覆盖服务端刻");

        // 模拟 /tick rate 4（单刻 250 ms，超出 10～50 TPS 支持区间）：应立即停用前导模式并让 1.12.2 睡眠回落原版
        controller.beforeServerTick(nextTarget3, 250_000_000L, false, false);
        assertFalse(controller.isLeadInputActive(), "极慢刻速（< 10 TPS）下应立即关闭前导模式");
        assertEquals(TickLockstepController.SERVER_IDLE_FALLBACK_SLEEP, controller.waitServerIdleOrClientInput(10L));

        controller.endSingleplayerSession();
    }

    @Test
    void displayExactTickBoundaryProgressPreventsStaleFrameSnapback() {
        // 瞬时变换与初始状态直接返回 1.0
        assertEquals(1.0f, MobAnimationMath.computeDisplayExactTickBoundaryProgress(100L, 95L, 0), 1e-6f);
        assertEquals(1.0f, MobAnimationMath.computeDisplayExactTickBoundaryProgress(100L, Long.MIN_VALUE, 10), 1e-6f);

        // 尚未到起始刻（delay > 0）返回 0.0
        assertEquals(0.0f, MobAnimationMath.computeDisplayExactTickBoundaryProgress(100L, 102L, 10), 1e-6f);

        // 10 刻动画运行至第 5 刻边界精确返回 0.5（不受上一帧渲染 partialTick 漂移影响）
        assertEquals(0.5f, MobAnimationMath.computeDisplayExactTickBoundaryProgress(105L, 100L, 10), 1e-6f);

        // 第 10 刻边界精确完成返回 1.0（连续第二段变换零回弹衔接）
        assertEquals(1.0f, MobAnimationMath.computeDisplayExactTickBoundaryProgress(110L, 100L, 10), 1e-6f);
        assertEquals(1.0f, MobAnimationMath.computeDisplayExactTickBoundaryProgress(150L, 100L, 10), 1e-6f);
    }

    @Test
    void mc264BackportsAndVersionMasksAreAccurate() {
        SoloSyncConfig defaults = new SoloSyncConfig();
        assertTrue(defaults.fixExperienceOrbLavaDesync);
        assertTrue(defaults.fixArmorStandSpawnRotation);
        assertTrue(defaults.fix263DelayedBlockBreakSync);
        assertTrue(defaults.fixCreativeAttackBreakDelay);
        assertTrue(defaults.fixCrowdPathStuckJitter);
        assertTrue(defaults.fixGhostBlockAndItemFrameSync);

        // 经验球熔岩确定性弹跳：同 UUID 同刻在客户端与服务端产出严格一致的速度，且水平分量落在 [-0.2, 0.2]、垂直恒为 0.2
        double[] clientVel = MobAnimationMath.computeSyncedLavaBounceVelocity(0x123456789ABCDEF0L, 4096L);
        double[] serverVel = MobAnimationMath.computeSyncedLavaBounceVelocity(0x123456789ABCDEF0L, 4096L);
        assertArrayEquals(serverVel, clientVel, 0.0);
        assertEquals(0.2, clientVel[1], 1e-9);
        assertTrue(clientVel[0] >= -0.2 && clientVel[0] <= 0.2);
        assertTrue(clientVel[2] >= -0.2 && clientVel[2] <= 0.2);

        // 校验 26.4 版本掩码：原生已修项自动排除，26.4 仍存在的项自动保留
        Set<String> keys264 = new HashSet<>();
        for (SoloSyncConfigSchema.OptionSpec<?> spec : SoloSyncConfigSchema.optionsForVersion(SoloSyncConfigSchema.MC_26_4)) {
            keys264.add(spec.key);
        }
        assertFalse(keys264.contains("deferEntitySyncAfterTick"));
        assertFalse(keys264.contains("fixKnockbackSyncDelay"));
        assertFalse(keys264.contains("fix263StepInterpolationStutter"));
        assertFalse(keys264.contains("fixExperienceOrbLavaDesync"));
        assertFalse(keys264.contains("fixArmorStandSpawnRotation"));
        assertFalse(keys264.contains("fix263DelayedBlockBreakSync"));
        assertFalse(keys264.contains("fixCrowdPathStuckJitter"));
        assertFalse(keys264.contains("fixGhostBlockAndItemFrameSync"));
        assertTrue(keys264.contains("fix263TickStepInterpolation"));
        assertTrue(keys264.contains("fixCreativeAttackBreakDelay"));
        assertTrue(keys264.contains("fixDisplayEntityInterpolationSync"));
        assertTrue(keys264.contains("tickLockstep"));
    }
}
