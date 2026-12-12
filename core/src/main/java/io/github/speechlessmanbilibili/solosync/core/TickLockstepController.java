/*
 * SoloSync - Singleplayer tick synchronization and vanilla visual fixes for Minecraft.
 * Copyright (C) 2026 Speechlessmanbilibili
 *
 * SPDX-License-Identifier: MIT
 */

package io.github.speechlessmanbilibili.solosync.core;

import java.util.Locale;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 单人模式客户端与内置服务端交替锁步与全零阻塞动态前导调度控制器。
 *
 * <p>核心目标：
 * <ul>
 *   <li>在内置服务端运行稳定时，让服务端与客户端严格按“服务端 1 刻、客户端 1 刻”交替推进，消除双线程相位漂移与拍频抖动。</li>
 *   <li>默认开启<b>全零阻塞动态前导离散输入引擎</b>：根据服务端实时 MSPT 动态计算前导窗口（1.5～22 ms），
 *       在逻辑刻边界前的渲染帧尾异步派发按键与交互输入并唤醒服务端在独立 CPU 核提前运算；
 *       客户端全程 0 ms 阻塞，无论是 240 Hz 满载、垂直同步还是不锁帧 400～1000 FPS 均零掉帧，
 *       同时保住单时钟渲染与约 30 ms 级离散/击退响应和 2～10 ms 级怪物位姿新鲜度。</li>
 *   <li>维护低阻尼纳秒级锁相锚点，跨刻边界连续对齐客户端局部刻，消除 75 Hz、90 FPS、144 Hz、165 Hz 与 240 Hz 屏上的速度锯齿。</li>
 *   <li>在服务端等待客户端时返回实际等待纳秒数，供内置服务端补偿 {@code nextTickTimeNanos}，隔断客户端短卡顿向服务端追刻的反向传播。</li>
 *   <li>无锁维护上一刻追踪范围内常规活跃实体总数，供类型分流与超预算动态距离 LOD 实时共享。</li>
 * </ul>
 */
public final class TickLockstepController {

    /** 判定单刻卡顿的宽容倍率，高于目标刻长 1.15 倍即认为服务端跟不上目标 TPS */
    private static final double LAG_DURATION_RATIO = 1.15;

    /** 判定两次刻间隔异常偏长的宽容倍率 */
    private static final double LAG_INTERVAL_RATIO = 1.45;

    /** 服务端等待客户端消费上一刻的最大安全阻塞时长（纳秒），防极端情况下死锁 */
    private static final long MAX_SERVER_WAIT_NANOS = 200_000_000L;

    /** 脱锁开启且关闭纳秒锁相模式时，客户端等待服务端出刻的极短微等待上限（纳秒） */
    private static final long MAX_PHASE_MICRO_WAIT_NANOS = 3_000_000L;

    /** 距离理论服务端出刻时刻小于此提前量时，旧式微等待模式才触发同帧咬合 */
    private static final long IMMINENT_TICK_LEAD_NANOS = 4_000_000L;

    /** 脱锁开启时旧式 beforeClientTick 直接等待的最大窗口（纳秒） */
    private static final long MAX_CLIENT_WAIT_WHEN_UNLOCKABLE_NANOS = 12_000_000L;

    /** 脱锁关闭时客户端等待服务端的最大安全上限（纳秒） */
    private static final long MAX_CLIENT_WAIT_STRICT_NANOS = 150_000_000L;

    /** 客户端长时间卡顿后允许保留的未消费服务端刻积压上限，超过则直接快进对齐最新刻 */
    private static final long MAX_PENDING_BACKLOG = 4L;

    /** 锁相环低阻尼跟踪系数：平滑吸收 1～3 ms 服务端执行抖动，不跟随瞬时毛刺跳变 */
    private static final double PHASE_PLL_ALPHA = 0.15;

    /** HOLD_AT_END 阶段接受自然连续相位的最低阈值，低于该值说明时钟存在异常偏移，直接钳制到刻尾防倒退 */
    private static final float HOLD_NATURAL_PHASE_MIN = 0.85f;

    /** 服务端单刻最长补偿客户端等待的时间上限（纳秒），避免极端场景下过度推迟服务端调度 */
    public static final long MAX_SERVER_CLOCK_COMPENSATION_NANOS = 250_000_000L;

    /** 动态前导引擎允许的最小单刻目标时长（20 ms = 50 TPS） */
    public static final long LEAD_INPUT_MIN_TICK_NANOS = 20_000_000L;

    /** 动态前导引擎允许的最大单刻目标时长（100 ms = 10 TPS，避免与服务端等待上限冲突） */
    public static final long LEAD_INPUT_MAX_TICK_NANOS = 100_000_000L;

    /** 动态前导窗口下限（1.5 ms），涵盖 Netty 栅栏与跨核唤醒开销 */
    private static final long MIN_LEAD_NANOS = 1_500_000L;

    /** 动态前导窗口上限（22 ms），保证大重载下仍维持正常 20 TPS 交替相位 */
    private static final long MAX_LEAD_NANOS = 22_000_000L;

    /** 动态前导窗口固有安全余量（0.5 ms），吸收跨核唤醒与调度微小抖动 */
    private static final long LEAD_SAFETY_MARGIN_NANOS = 500_000L;

    /** 前导模式下客户端刻边界提前容忍量（0.25 ms），避免亚毫秒浮点/时钟抖动导致多等一整帧 */
    private static final long PHASE_EARLY_TOLERANCE_NANOS = 250_000L;

    /** 当服务端 MSPT 回落导致前导窗口收窄时，服务端在 beforeServerTick 等待客户端新前导信号的最大上限（18 ms） */
    private static final long MAX_LEAD_SERVER_PHASE_WAIT_NANOS = 18_000_000L;

    /** 渲染 CPU 耗时 EMA 采样钳制范围，过滤窗口拖拽、最小化与切屏造成的异常尖峰 */
    private static final long MIN_RENDER_CPU_SAMPLE_NANOS = 200_000L;
    private static final long MAX_RENDER_CPU_SAMPLE_NANOS = 30_000_000L;
    private static final long MIN_FRAME_PERIOD_SAMPLE_NANOS = 500_000L;
    private static final long MAX_FRAME_PERIOD_SAMPLE_NANOS = 50_000_000L;

    /** 1.12.2 服务端空闲等待结果：已退出前导模式，调用方应回退原版 Thread.sleep */
    public static final int SERVER_IDLE_FALLBACK_SLEEP = -1;

    /** 1.12.2 服务端空闲等待结果：等待满原定睡眠时长自然到期 */
    public static final int SERVER_IDLE_TIMED_OUT = 0;

    /** 1.12.2 服务端空闲等待结果：收到客户端前导输入被提前唤醒 */
    public static final int SERVER_IDLE_WOKE_FOR_INPUT = 1;

    private static final TickLockstepController GLOBAL = new TickLockstepController();

    /** 客户端准备推进逻辑刻时的调度决策 */
    public enum ClientTickDecision {
        /** 按锁步交替节奏执行本次客户端刻 */
        PROCEED_LOCKSTEP,
        /** 按原版自由节奏执行本次客户端刻（未启用、多人模式或服务端卡顿已脱锁） */
        PROCEED_FREE,
        /** 锁步模式下服务端本刻尚未产出，跳过本次冗余推进避免客户端超前 */
        SKIP_AHEAD
    }

    /** 锁步调度后对客户端局部刻计时器相位的同步指令 */
    public enum TimerPhaseAction {
        /** 保持原版计时器余刻与基准不变 */
        KEEP,
        /** 锁步触发消费服务端新刻，将客户端局部刻对齐至 {@link ClientTickSchedule#targetPartialTick} */
        RESET_TO_ZERO,
        /** 锁步跳过早到的冗余客户端刻，将局部刻保持在 {@link ClientTickSchedule#targetPartialTick} 以防画面倒退跳变 */
        HOLD_AT_END
    }

    /** 锁步模式下单帧客户端逻辑刻数量与计时器相位协同决策 */
    public static final class ClientTickSchedule {
        public final int tickCount;
        public final TimerPhaseAction phaseAction;
        /** 当 phaseAction 为 RESET_TO_ZERO 或 HOLD_AT_END 时应当对齐的目标局部刻（范围 [0.0f, 0.9999f]） */
        public final float targetPartialTick;

        public ClientTickSchedule(int tickCount, TimerPhaseAction phaseAction, float targetPartialTick) {
            this.tickCount = tickCount;
            this.phaseAction = phaseAction;
            this.targetPartialTick = PartialTickCalculator.clampPartialTick(targetPartialTick);
        }

        public static ClientTickSchedule keep(int tickCount) {
            return new ClientTickSchedule(tickCount, TimerPhaseAction.KEEP, 0.0f);
        }

        public static ClientTickSchedule resetToZero() {
            return new ClientTickSchedule(1, TimerPhaseAction.RESET_TO_ZERO, 0.0f);
        }

        public static ClientTickSchedule alignToPhase(float targetPartialTick) {
            return new ClientTickSchedule(1, TimerPhaseAction.RESET_TO_ZERO, targetPartialTick);
        }

        public static ClientTickSchedule holdAtEnd() {
            return new ClientTickSchedule(0, TimerPhaseAction.HOLD_AT_END, PartialTickCalculator.MAX_PARTIAL_TICK);
        }

        public static ClientTickSchedule holdAtPhase(float targetPartialTick) {
            return new ClientTickSchedule(0, TimerPhaseAction.HOLD_AT_END, targetPartialTick);
        }
    }

    /** F3 调试界面与测试专用的只读遥测快照（热路径零分配，仅在主动查询时构造） */
    public static final class TelemetrySnapshot {
        public final boolean singleplayerSessionActive;
        public final boolean locked;
        public final boolean leadInputActive;
        public final boolean paused;
        public final boolean frozen;
        public final boolean lanPublished;
        public final boolean backpressureActive;
        public final int trackedNormalEntityCount;
        public final long lastServerTickDurationNanos;
        public final long targetTickNanos;
        public final long lastPhaseErrorNanos;
        public final long currentLeadNanos;
        public final long leadTotalTicks;
        public final long leadOnTimeHits;
        public final long unlockCount;

        public TelemetrySnapshot(boolean singleplayerSessionActive,
                                 boolean locked,
                                 boolean leadInputActive,
                                 boolean paused,
                                 boolean frozen,
                                 boolean lanPublished,
                                 boolean backpressureActive,
                                 int trackedNormalEntityCount,
                                 long lastServerTickDurationNanos,
                                 long targetTickNanos,
                                 long lastPhaseErrorNanos,
                                 long currentLeadNanos,
                                 long leadTotalTicks,
                                 long leadOnTimeHits,
                                 long unlockCount) {
            this.singleplayerSessionActive = singleplayerSessionActive;
            this.locked = locked;
            this.leadInputActive = leadInputActive;
            this.paused = paused;
            this.frozen = frozen;
            this.lanPublished = lanPublished;
            this.backpressureActive = backpressureActive;
            this.trackedNormalEntityCount = trackedNormalEntityCount;
            this.lastServerTickDurationNanos = lastServerTickDurationNanos;
            this.targetTickNanos = targetTickNanos;
            this.lastPhaseErrorNanos = lastPhaseErrorNanos;
            this.currentLeadNanos = currentLeadNanos;
            this.leadTotalTicks = leadTotalTicks;
            this.leadOnTimeHits = leadOnTimeHits;
            this.unlockCount = unlockCount;
        }
    }

    /** 使用 ReentrantLock + Condition.awaitNanos 替代 Object.wait(ms, ns)，规避 Windows 下非零纳秒进位 1 ms 的抖动 */
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition stateChanged = lock.newCondition();

    private volatile boolean singleplayerSessionActive = false;
    private volatile boolean lanPublished = false;
    private volatile boolean locked = false;
    private volatile boolean paused = false;
    private volatile boolean frozen = false;
    private volatile long targetTickNanos = SoloSyncConstants.DEFAULT_NANOS_PER_TICK;
    private volatile long lastServerTickDurationSnapshotNanos = 0L;
    private volatile long lastPhaseErrorNanos = 0L;
    private volatile long unlockCount = 0L;
    private volatile boolean leadInputActive = false;
    private volatile long volatileClientInputSeq = 0L;
    private volatile long volatileServerTickSeq = 0L;
    private volatile long volatileLastServerTickStartNanos = 0L;
    private volatile boolean hasVolatileLastServerTickStart = false;
    private volatile Thread serverThread = null;
    private volatile long volatileEmaRenderCpuNanos = 1_500_000L;
    private volatile long volatileEmaFramePeriodNanos = 4_166_667L;
    private volatile int lastTickTrackedNormalEntities = 0;

    /** 仅在内置服务端线程中累加，于 afterServerTick 末尾原子发布至 lastTickTrackedNormalEntities 并清零 */
    private int currentTickTrackedNormalEntities = 0;

    private long serverTickSeq = 0L;
    private long consumedServerTickSeq = 0L;
    private long clientInputSeq = 0L;
    private boolean leadInputArmed = false;
    private long leadPendingServerSeq = 0L;
    private long leadDispatchedTargetAnchorNanos = 0L;
    private long clientTickAnchorNanos = 0L;
    private boolean hasClientTickAnchor = false;
    private long emaServerMsptNanos = 2_500_000L;
    private long emaServerMsptDevNanos = 400_000L;
    private boolean hasEmaServerMspt = false;
    private long leadTotalTicks = 0L;
    private long leadOnTimeHits = 0L;

    private long lastServerTickStartNanos = 0L;
    private boolean hasLastServerTickStart = false;
    private long prevServerTickStartNanos = 0L;
    private boolean hasPrevServerTickStart = false;
    private long lastServerTickEndNanos = 0L;
    private boolean hasLastServerTickEnd = false;
    private long serverPhaseAnchorNanos = 0L;
    private boolean hasServerPhaseAnchor = false;
    private long lastServerTickDurationNanos = 0L;
    private long lastServerWaitNanos = 0L;
    private long stableSinceNanos = 0L;
    private boolean hasStableSince = false;
    private long microWaitedForServerSeq = -1L;

    public static TickLockstepController getInstance() {
        return GLOBAL;
    }

    /**
     * 启动新的单人本地会话并清空旧状态。
     * 初始先进入稳定观察窗口，待服务端稳定后再锁定，防止世界刚加载的卡顿尖峰触发抖动。
     */
    public void beginSingleplayerSession(long nowNanos) {
        lock.lock();
        try {
            singleplayerSessionActive = true;
            lanPublished = false;
            locked = false;
            paused = false;
            frozen = false;
            targetTickNanos = SoloSyncConstants.DEFAULT_NANOS_PER_TICK;
            serverTickSeq = 0L;
            consumedServerTickSeq = 0L;
            clientInputSeq = 0L;
            volatileClientInputSeq = 0L;
            volatileServerTickSeq = 0L;
            leadInputActive = false;
            leadInputArmed = false;
            leadPendingServerSeq = 0L;
            leadDispatchedTargetAnchorNanos = 0L;
            clientTickAnchorNanos = 0L;
            hasClientTickAnchor = false;
            emaServerMsptNanos = 2_500_000L;
            emaServerMsptDevNanos = 400_000L;
            hasEmaServerMspt = false;
            leadTotalTicks = 0L;
            leadOnTimeHits = 0L;
            volatileEmaRenderCpuNanos = 1_500_000L;
            volatileEmaFramePeriodNanos = 4_166_667L;
            currentTickTrackedNormalEntities = 0;
            lastTickTrackedNormalEntities = 0;
            volatileLastServerTickStartNanos = 0L;
            hasVolatileLastServerTickStart = false;
            lastServerTickStartNanos = 0L;
            hasLastServerTickStart = false;
            prevServerTickStartNanos = 0L;
            hasPrevServerTickStart = false;
            lastServerTickEndNanos = 0L;
            hasLastServerTickEnd = false;
            serverPhaseAnchorNanos = 0L;
            hasServerPhaseAnchor = false;
            lastServerTickDurationNanos = 0L;
            lastServerTickDurationSnapshotNanos = 0L;
            lastPhaseErrorNanos = 0L;
            unlockCount = 0L;
            lastServerWaitNanos = 0L;
            stableSinceNanos = nowNanos;
            hasStableSince = true;
            microWaitedForServerSeq = -1L;
            stateChanged.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /**
     * 结束单人会话并立即唤醒全部可能处于等待状态的线程。
     */
    public void endSingleplayerSession() {
        lock.lock();
        try {
            singleplayerSessionActive = false;
            lanPublished = false;
            locked = false;
            paused = false;
            frozen = false;
            hasStableSince = false;
            hasLastServerTickStart = false;
            hasPrevServerTickStart = false;
            hasLastServerTickEnd = false;
            hasServerPhaseAnchor = false;
            lastServerTickDurationNanos = 0L;
            lastServerTickDurationSnapshotNanos = 0L;
            lastPhaseErrorNanos = 0L;
            unlockCount = 0L;
            leadInputActive = false;
            leadInputArmed = false;
            leadPendingServerSeq = 0L;
            leadDispatchedTargetAnchorNanos = 0L;
            hasClientTickAnchor = false;
            hasEmaServerMspt = false;
            leadTotalTicks = 0L;
            leadOnTimeHits = 0L;
            currentTickTrackedNormalEntities = 0;
            lastTickTrackedNormalEntities = 0;
            clientInputSeq = 0L;
            volatileClientInputSeq = 0L;
            volatileServerTickSeq = 0L;
            volatileLastServerTickStartNanos = 0L;
            hasVolatileLastServerTickStart = false;
            serverThread = null;
            microWaitedForServerSeq = -1L;
            stateChanged.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /**
     * 更新内置服务端是否已对局域网公开的状态。
     * 开启局域网联机后立刻解除锁步并唤醒等待线程，避免房主客户端状态阻塞联机玩家。
     */
    public void setLanPublished(boolean published, long nowNanos) {
        lock.lock();
        try {
            if (this.lanPublished == published) {
                return;
            }
            this.lanPublished = published;
            if (published) {
                this.locked = false;
                this.hasStableSince = false;
                this.hasPrevServerTickStart = false;
                this.hasServerPhaseAnchor = false;
                this.lastPhaseErrorNanos = 0L;
                this.leadInputActive = false;
                this.leadInputArmed = false;
                this.leadPendingServerSeq = 0L;
                this.hasClientTickAnchor = false;
                this.microWaitedForServerSeq = -1L;
            } else {
                this.hasPrevServerTickStart = false;
                this.hasServerPhaseAnchor = false;
                this.consumedServerTickSeq = this.serverTickSeq;
                this.stableSinceNanos = nowNanos;
                this.hasStableSince = true;
            }
            stateChanged.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /**
     * 客户端或服务端暂停状态变化时调用，避免暂停菜单期间互相等待，并在恢复后平滑延续既有锁步状态而不强制脱锁 3 秒。
     */
    public void setPaused(boolean isPaused, long nowNanos) {
        lock.lock();
        try {
            if (this.paused == isPaused) {
                return;
            }
            this.paused = isPaused;
            if (isPaused) {
                hasPrevServerTickStart = false;
                hasLastServerTickEnd = false;
                hasServerPhaseAnchor = false;
                lastPhaseErrorNanos = 0L;
                leadInputActive = false;
                leadInputArmed = false;
                leadPendingServerSeq = 0L;
                hasClientTickAnchor = false;
                microWaitedForServerSeq = -1L;
            } else {
                // 取消暂停后重置间隔与锁相基准，避免把暂停时长误判为服务端卡顿
                hasPrevServerTickStart = false;
                lastServerTickEndNanos = nowNanos;
                hasLastServerTickEnd = true;
                serverPhaseAnchorNanos = nowNanos;
                hasServerPhaseAnchor = true;
                clientTickAnchorNanos = nowNanos;
                hasClientTickAnchor = true;
                consumedServerTickSeq = serverTickSeq;
                clientInputSeq = serverTickSeq;
                volatileClientInputSeq = clientInputSeq;
                leadPendingServerSeq = 0L;
                microWaitedForServerSeq = -1L;
                if (!locked) {
                    stableSinceNanos = nowNanos;
                    hasStableSince = true;
                }
            }
            stateChanged.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /**
     * 在服务端实体同步遍历阶段记录一个处于追踪范围内且属于常规活跃类别的实体（零分配、仅限服务端主线程调用）。
     */
    public void recordTrackedNormalEntity() {
        this.currentTickTrackedNormalEntities++;
    }

    /**
     * 获取上一服务端刻统计到的追踪范围内常规活跃实体总数（无锁 volatile 读取，供服务端与客户端 LOD 共享）。
     */
    public int getLastTrackedNormalEntityCount() {
        return this.lastTickTrackedNormalEntities;
    }

    /**
     * 在客户端每帧渲染提交结束后更新渲染 CPU 耗时与帧周期平滑估计，供前导引擎精确预测下一帧触发时机（无锁零分配）。
     */
    public void recordClientFrameTiming(long renderCpuNanos, long framePeriodNanos) {
        if (renderCpuNanos >= MIN_RENDER_CPU_SAMPLE_NANOS && renderCpuNanos <= MAX_RENDER_CPU_SAMPLE_NANOS) {
            long prev = this.volatileEmaRenderCpuNanos;
            this.volatileEmaRenderCpuNanos = (prev * 90L + renderCpuNanos * 10L) / 100L;
        }
        if (framePeriodNanos >= MIN_FRAME_PERIOD_SAMPLE_NANOS && framePeriodNanos <= MAX_FRAME_PERIOD_SAMPLE_NANOS) {
            long prev = this.volatileEmaFramePeriodNanos;
            this.volatileEmaFramePeriodNanos = (prev * 90L + framePeriodNanos * 10L) / 100L;
        }
    }

    /**
     * 在内置服务端即将执行新一刻前调用。
     * 锁步生效且允许阻塞时，等待客户端消费完上一服务端刻；
     * 若前导模式激活且服务端时钟因 MSPT 回落而早于客户端前导触发点，最多等待 18 ms 贴合新前导相位并补偿 {@code nextTickTimeNanos}。
     */
    public long beforeServerTick(long nowNanos, long currentTargetTickNanos, boolean isFrozen, boolean allowWait) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        lock.lock();
        try {
            serverThread = Thread.currentThread();
            currentTickTrackedNormalEntities = 0;
            updateTickRateLocked(currentTargetTickNanos, isFrozen);
            if (!singleplayerSessionActive || lanPublished || !cfg.tickLockstep || paused || isFrozen) {
                lastServerTickStartNanos = nowNanos;
                hasLastServerTickStart = true;
                lastServerWaitNanos = 0L;
                return 0L;
            }

            long waitedNanos = 0L;
            // 第一阶段：等待客户端消费上一服务端刻（最多 200 ms 安全封顶）
            if (allowWait && locked && serverTickSeq > consumedServerTickSeq) {
                long waitStart = System.nanoTime();
                long maxWaitNanos = Math.min(Math.max(targetTickNanos * 2L, 80_000_000L), MAX_SERVER_WAIT_NANOS);
                long deadline = waitStart + maxWaitNanos;
                while (singleplayerSessionActive && !lanPublished && SoloSyncConfig.get().tickLockstep
                        && locked && !paused && !frozen
                        && serverTickSeq > consumedServerTickSeq
                        && !Thread.currentThread().isInterrupted()) {
                    long remaining = deadline - System.nanoTime();
                    if (remaining <= 0L) {
                        break;
                    }
                    if (!awaitNanosLocked(remaining)) {
                        break;
                    }
                }
                waitedNanos += Math.max(0L, System.nanoTime() - waitStart);
            }

            // 第二阶段：前导模式下若 MSPT 降低使前导窗口收窄，服务端至多微等 18 ms 贴合客户端下一次前导输入，永不阻塞 TPS
            if (allowWait && locked && isLeadInputActiveLocked(SoloSyncConfig.get())
                    && serverTickSeq <= consumedServerTickSeq
                    && clientInputSeq <= serverTickSeq) {
                long phaseWaitStart = System.nanoTime();
                long phaseDeadline = phaseWaitStart + MAX_LEAD_SERVER_PHASE_WAIT_NANOS;
                while (singleplayerSessionActive && !lanPublished && SoloSyncConfig.get().tickLockstep
                        && locked && !paused && !frozen
                        && isLeadInputActiveLocked(SoloSyncConfig.get())
                        && clientInputSeq <= serverTickSeq
                        && !Thread.currentThread().isInterrupted()) {
                    long remaining = phaseDeadline - System.nanoTime();
                    if (remaining <= 0L) {
                        break;
                    }
                    if (!awaitNanosLocked(remaining)) {
                        break;
                    }
                }
                waitedNanos += Math.max(0L, System.nanoTime() - phaseWaitStart);
            }

            // 等待期间若被暂停或冻结唤醒，不可把旧起始时间写回 prevServerTickStartNanos 覆盖暂停重置
            if (paused || frozen) {
                hasPrevServerTickStart = false;
            } else if (hasLastServerTickStart) {
                prevServerTickStartNanos = lastServerTickStartNanos;
                hasPrevServerTickStart = true;
            } else {
                hasPrevServerTickStart = false;
            }
            lastServerTickStartNanos = nowNanos + waitedNanos;
            hasLastServerTickStart = true;
            volatileLastServerTickStartNanos = lastServerTickStartNanos;
            hasVolatileLastServerTickStart = true;
            lastServerWaitNanos = waitedNanos;
            return Math.min(waitedNanos, MAX_SERVER_CLOCK_COMPENSATION_NANOS);
        } finally {
            lock.unlock();
        }
    }

    /**
     * 在内置服务端完成当前逻辑刻后调用。
     * 统计本刻耗时、更新平滑 MSPT 与活跃实体密度快照、推进锁相锚点并立即通知客户端。
     */
    public void afterServerTick(long nowNanos, long currentTargetTickNanos, boolean isFrozen) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        lock.lock();
        try {
            updateTickRateLocked(currentTargetTickNanos, isFrozen);
            if (!singleplayerSessionActive) {
                currentTickTrackedNormalEntities = 0;
                return;
            }

            // 原子发布本刻追踪范围内的常规活跃实体计数并复位计数器
            lastTickTrackedNormalEntities = currentTickTrackedNormalEntities;
            currentTickTrackedNormalEntities = 0;

            long start = hasLastServerTickStart ? lastServerTickStartNanos : nowNanos;
            long duration = Math.max(0L, nowNanos - start);
            lastServerTickDurationNanos = duration;
            lastServerTickDurationSnapshotNanos = duration;
            lastServerTickEndNanos = nowNanos;
            hasLastServerTickEnd = true;

            if (!paused && !isFrozen) {
                updateEmaServerMsptLocked(duration);
            }

            long interval = hasPrevServerTickStart
                    ? Math.max(0L, start - prevServerTickStartNanos - lastServerWaitNanos)
                    : targetTickNanos;

            boolean durationLag = duration > (long) (targetTickNanos * LAG_DURATION_RATIO);
            boolean intervalLag = hasPrevServerTickStart
                    && interval > (long) (targetTickNanos * LAG_INTERVAL_RATIO)
                    && duration > targetTickNanos / 2L;

            if (!cfg.tickLockstep || lanPublished || isFrozen) {
                locked = false;
                hasStableSince = false;
                hasServerPhaseAnchor = false;
                clearLeadStateLocked();
            } else if (paused) {
                // 玩家在服务端执行刻中途按下暂停时保留已有锁步与稳定累计，仅清空间隔与锁相锚点，防止取消暂停后再等 3 秒
                hasPrevServerTickStart = false;
                hasServerPhaseAnchor = false;
                clearLeadStateLocked();
            } else if (cfg.unlockOnServerLag && (durationLag || intervalLag)) {
                // 服务端掉出目标 TPS，立刻解除锁步以保障客户端 FPS 与相机跟手度
                unlockForLagLocked();
            } else {
                // 服务端未卡顿：累计连续稳定时长，满设定秒数（默认 3 秒）后进入锁步
                if (!locked) {
                    if (!hasStableSince) {
                        stableSinceNanos = nowNanos;
                        hasStableSince = true;
                    }
                    long requiredStableNanos = (long) (cfg.lockstepRecoverySeconds * 1_000_000_000.0);
                    if (nowNanos - stableSinceNanos >= requiredStableNanos) {
                        locked = true;
                        consumedServerTickSeq = serverTickSeq;
                        serverPhaseAnchorNanos = nowNanos;
                        hasServerPhaseAnchor = true;
                        microWaitedForServerSeq = -1L;
                    }
                } else if (!isLeadInputActiveLocked(cfg)) {
                    advancePhaseAnchorLocked(nowNanos);
                }
            }

            serverTickSeq++;
            volatileServerTickSeq = serverTickSeq;
            updateLeadInputStateLocked(cfg, isFrozen);
            stateChanged.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /**
     * 客户端在每帧尝试执行逻辑刻之前调用（兼容旧式单刻判定入口）。
     */
    public ClientTickDecision beforeClientTick(boolean isPaused, boolean isFrozen, boolean allowWait) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        lock.lock();
        try {
            if (!singleplayerSessionActive || lanPublished || !cfg.tickLockstep || isPaused || isFrozen || paused || frozen) {
                return ClientTickDecision.PROCEED_FREE;
            }
            if (!locked) {
                return ClientTickDecision.PROCEED_FREE;
            }

            if (serverTickSeq > consumedServerTickSeq) {
                return ClientTickDecision.PROCEED_LOCKSTEP;
            }

            if (!allowWait) {
                return ClientTickDecision.SKIP_AHEAD;
            }

            long waitBudget = cfg.unlockOnServerLag
                    ? Math.min(Math.max(targetTickNanos / 4L, 4_000_000L), MAX_CLIENT_WAIT_WHEN_UNLOCKABLE_NANOS)
                    : Math.min(Math.max(targetTickNanos * 2L, 60_000_000L), MAX_CLIENT_WAIT_STRICT_NANOS);
            long deadline = System.nanoTime() + waitBudget;
            while (singleplayerSessionActive && !lanPublished && SoloSyncConfig.get().tickLockstep
                    && locked && !paused && !frozen
                    && serverTickSeq <= consumedServerTickSeq
                    && !Thread.currentThread().isInterrupted()) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0L) {
                    break;
                }
                if (!awaitNanosLocked(remaining)) {
                    break;
                }
            }

            if (serverTickSeq > consumedServerTickSeq) {
                return ClientTickDecision.PROCEED_LOCKSTEP;
            }

            if (cfg.unlockOnServerLag) {
                unlockForLagLocked();
                stateChanged.signalAll();
                return ClientTickDecision.PROCEED_FREE;
            }
            return ClientTickDecision.SKIP_AHEAD;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 客户端完成一次逻辑刻后调用（默认采用系统单调时钟），单步递进已消费服务端刻序号并按需在周期边界平滑激活前导模式。
     */
    public void afterClientTick() {
        afterClientTick(System.nanoTime());
    }

    /**
     * 客户端完成一次逻辑刻后调用（支持显式传入单调时钟纳秒戳，便于确定性单元测试）。
     */
    public void afterClientTick(long nowNanos) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        lock.lock();
        try {
            if (!singleplayerSessionActive) {
                return;
            }
            if (consumedServerTickSeq < serverTickSeq) {
                consumedServerTickSeq++;
                // 在客户端刚消费完最新服务端刻的周期边界平滑激活全零阻塞动态前导引擎，消除首刻相位跳变
                if (leadInputArmed && consumedServerTickSeq == serverTickSeq
                        && isLeadInputEligibleLocked(cfg)) {
                    leadInputArmed = false;
                    leadPendingServerSeq = 0L;
                    clientInputSeq = serverTickSeq;
                    volatileClientInputSeq = clientInputSeq;
                    clientTickAnchorNanos = hasServerPhaseAnchor ? serverPhaseAnchorNanos : nowNanos;
                    hasClientTickAnchor = true;
                    leadInputActive = true;
                }
                stateChanged.signalAll();
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * 在客户端渲染帧尾（提交画面之后、进入垂直同步或限帧睡眠之前）判断是否应立刻提前派发离散输入并异步唤醒服务端。
     * 全程 0 ms 阻塞，同时适用于 240 Hz 限帧、240 Hz 满载、垂直同步与不锁帧 400～1000 FPS。
     *
     * @param nowNanos                    当前单调时钟纳秒戳
     * @param expectedNextFrameStartNanos 预计下一帧开始的单调时钟纳秒戳（不锁帧时可直接传 {@code nowNanos}）
     * @param isPaused                    客户端是否处于暂停态
     * @param isFrozen                    客户端世界是否处于 /tick freeze 冻结态
     * @return true 表示应立刻在当前帧尾派发离散输入并调用 {@link #onEarlyInputDispatchedAndWakeServer(long)}
     */
    public boolean shouldDispatchEarlyInput(long nowNanos,
                                            long expectedNextFrameStartNanos,
                                            boolean isPaused,
                                            boolean isFrozen) {
        if (!leadInputActive || isPaused || isFrozen) {
            return false;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        lock.lock();
        try {
            if (!isLeadInputActiveLocked(cfg)) {
                return false;
            }
            if (leadPendingServerSeq != 0L || serverTickSeq > consumedServerTickSeq) {
                return false;
            }
            // 防超速护栏：距上一次服务端刻起跑不得少于 55% 目标刻长，彻底杜绝异常唤醒触发 >20 TPS
            if (hasLastServerTickStart && (nowNanos - lastServerTickStartNanos) < (targetTickNanos * 55L) / 100L) {
                return false;
            }
            long nextTarget = resolveNextClientTickTargetLocked(nowNanos);
            long leadNanos = computeLeadNanosLocked();
            long nextOpportunityNanos = Math.max(nowNanos, expectedNextFrameStartNanos) + volatileEmaRenderCpuNanos;
            return nextOpportunityNanos >= (nextTarget - leadNanos);
        } finally {
            lock.unlock();
        }
    }

    /**
     * 客户端在帧尾完成离散输入派发与 Netty C2S 通道栅栏后调用：
     * 立即以零阻塞方式唤醒内置服务端在独立 CPU 核上提前执行本刻，绝不阻塞客户端渲染线程。
     *
     * @return true 表示本次成功登记前导任务并已发出唤醒信号
     */
    public boolean onEarlyInputDispatchedAndWakeServer(long nowNanos) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        lock.lock();
        try {
            if (!singleplayerSessionActive || !isLeadInputActiveLocked(cfg)) {
                return false;
            }
            if (leadPendingServerSeq != 0L) {
                return false;
            }
            long targetSeq = serverTickSeq + 1L;
            leadPendingServerSeq = targetSeq;
            leadDispatchedTargetAnchorNanos = resolveNextClientTickTargetLocked(nowNanos);
            if (clientInputSeq < targetSeq) {
                clientInputSeq = targetSeq;
                volatileClientInputSeq = clientInputSeq;
            }
            stateChanged.signalAll();
            Thread st = this.serverThread;
            if (st != null) {
                LockSupport.unpark(st);
            }
            return true;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 计算锁步模式下当前帧应当执行的客户端刻次数以及客户端局部刻计时器相位同步策略。
     */
    public ClientTickSchedule coordinateClientTick(int vanillaTicks, boolean isPaused, boolean isFrozen, long nowNanos) {
        return coordinateClientTick(vanillaTicks, isPaused, isFrozen, nowNanos, true);
    }

    /**
     * 支持显式控制是否允许等待的锁步调度入口（便于确定性单元测试覆盖边界场景）。
     */
    public ClientTickSchedule coordinateClientTick(int vanillaTicks, boolean isPaused, boolean isFrozen,
                                                   long nowNanos, boolean allowWait) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        lock.lock();
        try {
            if (!singleplayerSessionActive || lanPublished || !cfg.tickLockstep || !locked
                    || isPaused || isFrozen || paused || frozen) {
                return ClientTickSchedule.keep(vanillaTicks);
            }

            // 默认开启的全零阻塞动态前导模式：全程 0 ms 等待，服务端提前算完静候刻边界，偶发毛刺平滑 HOLD_AT_END 零掉帧
            if (isLeadInputActiveLocked(cfg)) {
                return coordinateLeadClientTickLocked(cfg, vanillaTicks, nowNanos);
            }

            long pendingServerTicks = serverTickSeq - consumedServerTickSeq;
            if (pendingServerTicks > 0L) {
                if (pendingServerTicks > MAX_PENDING_BACKLOG) {
                    consumedServerTickSeq = serverTickSeq - 1L;
                    serverPhaseAnchorNanos = nowNanos;
                    hasServerPhaseAnchor = true;
                }
                return ClientTickSchedule.alignToPhase(computeAlignedPhaseLocked(cfg, nowNanos));
            }

            if (vanillaTicks <= 0) {
                return ClientTickSchedule.keep(0);
            }

            long stallThresholdNanos = (long) (targetTickNanos * LAG_INTERVAL_RATIO);
            long sinceLastServerEnd = hasLastServerTickEnd
                    ? Math.max(0L, nowNanos - lastServerTickEndNanos)
                    : 0L;

            if (cfg.unlockOnServerLag && sinceLastServerEnd > stallThresholdNanos) {
                unlockForLagLocked();
                stateChanged.signalAll();
                return ClientTickSchedule.keep(vanillaTicks);
            }

            long waitedNanos = 0L;
            boolean tickImminent = !hasLastServerTickEnd
                    || sinceLastServerEnd >= Math.max(0L, targetTickNanos - IMMINENT_TICK_LEAD_NANOS);
            boolean shouldWaitForServer = allowWait
                    && (!cfg.unlockOnServerLag
                    || (!cfg.nanosecondPhaseLockedTimer && tickImminent && microWaitedForServerSeq != serverTickSeq));
            if (shouldWaitForServer) {
                if (cfg.unlockOnServerLag) {
                    microWaitedForServerSeq = serverTickSeq;
                }
                long waitStart = System.nanoTime();
                long waitBudget = cfg.unlockOnServerLag
                        ? Math.min(Math.max(targetTickNanos / 12L, 1_000_000L), MAX_PHASE_MICRO_WAIT_NANOS)
                        : Math.min(Math.max(targetTickNanos * 2L, 60_000_000L), MAX_CLIENT_WAIT_STRICT_NANOS);
                long deadline = waitStart + waitBudget;
                while (singleplayerSessionActive && !lanPublished && SoloSyncConfig.get().tickLockstep
                        && locked && !paused && !frozen
                        && serverTickSeq <= consumedServerTickSeq
                        && !Thread.currentThread().isInterrupted()) {
                    long remaining = deadline - System.nanoTime();
                    if (remaining <= 0L) {
                        break;
                    }
                    if (!awaitNanosLocked(remaining)) {
                        break;
                    }
                }
                waitedNanos = Math.max(0L, System.nanoTime() - waitStart);
            }

            if (!singleplayerSessionActive || lanPublished || !SoloSyncConfig.get().tickLockstep || !locked || paused || frozen) {
                return ClientTickSchedule.keep(vanillaTicks);
            }

            long effectiveNowNanos = nowNanos + waitedNanos;
            if (serverTickSeq > consumedServerTickSeq) {
                return ClientTickSchedule.alignToPhase(computeAlignedPhaseLocked(cfg, effectiveNowNanos));
            }

            long effectiveSinceLastEnd = sinceLastServerEnd + waitedNanos;
            if (cfg.unlockOnServerLag && effectiveSinceLastEnd > stallThresholdNanos) {
                unlockForLagLocked();
                stateChanged.signalAll();
                return ClientTickSchedule.keep(vanillaTicks);
            }
            return ClientTickSchedule.holdAtPhase(computeHoldPhaseLocked(cfg, effectiveNowNanos));
        } finally {
            lock.unlock();
        }
    }

    /**
     * 全零阻塞动态前导模式的帧首客户端刻调度（全程不阻塞客户端线程）：
     * <ul>
     *   <li>未到目标 50 ms 刻边界前返回 keep(0)，让不锁帧或高刷屏持续丝滑渲染（服务端早到的离散包仍由原版每帧排空立即生效）。</li>
     *   <li>跨过刻边界且服务端新刻已就绪时，立刻消费新刻并按严格单调锚点对齐连续局部刻，确保稳定 20.000 TPS 无加速漂移。</li>
     *   <li>若偶发服务端 GC 毛刺导致刻边界时新刻尚未完工，绝不等待，直接返回 HOLD_AT_END 并在数毫秒后的下一帧无缝接回。</li>
     * </ul>
     */
    private ClientTickSchedule coordinateLeadClientTickLocked(SoloSyncConfig cfg, int vanillaTicks, long nowNanos) {
        long nextTarget = resolveNextClientTickTargetLocked(nowNanos);
        long pendingServerTicks = serverTickSeq - consumedServerTickSeq;

        if (pendingServerTicks <= 1L && nowNanos < (nextTarget - PHASE_EARLY_TOLERANCE_NANOS)) {
            // 若客户端计时器已提前溢出绕回 0.0（vanillaTicks > 0），必须钳制相位至刻尾而非 keep(0)，防止当帧画面倒退 50 ms
            if (vanillaTicks > 0) {
                return ClientTickSchedule.holdAtPhase(computeHoldPhaseLocked(cfg, nowNanos));
            }
            return ClientTickSchedule.keep(0);
        }

        if (pendingServerTicks > 0L) {
            if (pendingServerTicks > MAX_PENDING_BACKLOG) {
                consumedServerTickSeq = serverTickSeq - 1L;
                clientTickAnchorNanos = nowNanos;
                hasClientTickAnchor = true;
            }
            if (leadPendingServerSeq > 0L) {
                leadTotalTicks++;
                long onTimeSlack = Math.max(volatileEmaFramePeriodNanos, 4_500_000L) + 500_000L;
                if (nowNanos <= leadDispatchedTargetAnchorNanos + onTimeSlack) {
                    leadOnTimeHits++;
                }
                leadPendingServerSeq = 0L;
            }
            long anchorError = nowNanos - nextTarget;
            lastPhaseErrorNanos = anchorError;
            if (Math.abs(anchorError) > targetTickNanos / 2L) {
                clientTickAnchorNanos = nowNanos;
            } else {
                clientTickAnchorNanos = nextTarget;
            }
            hasClientTickAnchor = true;
            serverPhaseAnchorNanos = (nowNanos >= clientTickAnchorNanos) ? clientTickAnchorNanos : nowNanos;
            hasServerPhaseAnchor = true;
            return ClientTickSchedule.alignToPhase(computeAlignedPhaseLocked(cfg, nowNanos));
        }

        // 到达刻边界时服务端尚未产出：若此前因极低帧率（<20 FPS）未及触发帧尾前导，则立即补发唤醒
        if (leadPendingServerSeq == 0L) {
            long targetSeq = serverTickSeq + 1L;
            leadPendingServerSeq = targetSeq;
            leadDispatchedTargetAnchorNanos = nextTarget;
            if (clientInputSeq < targetSeq) {
                clientInputSeq = targetSeq;
                volatileClientInputSeq = clientInputSeq;
            }
            stateChanged.signalAll();
            Thread st = this.serverThread;
            if (st != null) {
                LockSupport.unpark(st);
            }
        }

        long stallThresholdNanos = (long) (targetTickNanos * LAG_INTERVAL_RATIO);
        long sinceLastServerEnd = hasLastServerTickEnd
                ? Math.max(0L, nowNanos - lastServerTickEndNanos)
                : Math.max(0L, nowNanos - nextTarget);
        if (cfg.unlockOnServerLag && sinceLastServerEnd > stallThresholdNanos) {
            unlockForLagLocked();
            stateChanged.signalAll();
            return ClientTickSchedule.keep(Math.max(1, vanillaTicks));
        }
        return ClientTickSchedule.holdAtPhase(computeHoldPhaseLocked(cfg, nowNanos));
    }

    /**
     * 仅返回锁步协调后客户端应执行刻次数的兼容入口。
     */
    public int adjustClientTickCount(int vanillaTicks, boolean isPaused, boolean isFrozen) {
        return coordinateClientTick(vanillaTicks, isPaused, isFrozen, System.nanoTime(), true).tickCount;
    }

    /** 当前是否处于活跃的单人本地会话（未对局域网公开） */
    public boolean isSingleplayerSessionActive() {
        return singleplayerSessionActive && !lanPublished;
    }

    /** 当前内置服务端是否已对局域网公开 */
    public boolean isLanPublished() {
        return lanPublished;
    }

    /** 当前是否正处于稳定锁步状态 */
    public boolean isLocked() {
        return singleplayerSessionActive && !lanPublished && locked && !paused && !frozen && SoloSyncConfig.get().tickLockstep;
    }

    /** 当前动态前导低延迟引擎是否已激活 */
    public boolean isLeadInputActive() {
        return leadInputActive && isLocked() && SoloSyncConfig.get().lowLatencyLeadInput;
    }

    /** 无锁快速判定客户端是否已发出前导输入并请求服务端立即执行本刻（默认采用系统单调时钟） */
    public boolean isLeadServerTickRequested() {
        return isLeadServerTickRequested(System.nanoTime());
    }

    /**
     * 无锁快速判定客户端是否已发出前导输入并请求服务端立即执行本刻，供服务端空闲等待循环提前唤醒。
     * 同时施加 55% 目标刻长的最小间隔防超速护栏，彻底杜绝异常时钟跳动或模式切换引发的 >20 TPS 瞬时双刻。
     */
    public boolean isLeadServerTickRequested(long nowNanos) {
        if (!isLeadInputActive() || volatileClientInputSeq <= volatileServerTickSeq) {
            return false;
        }
        if (hasVolatileLastServerTickStart) {
            long minInterval = (targetTickNanos * 55L) / 100L;
            if ((nowNanos - volatileLastServerTickStartNanos) < minInterval) {
                return false;
            }
        }
        return true;
    }

    /**
     * 供 1.12.2 服务端主循环替代固定 Thread.sleep：在前导模式下可被客户端前导输入立即打断唤醒。
     */
    public int waitServerIdleOrClientInput(long sleepMillis) {
        if (sleepMillis <= 0L) {
            return SERVER_IDLE_TIMED_OUT;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        lock.lock();
        try {
            serverThread = Thread.currentThread();
            if (!isLeadInputActiveLocked(cfg)) {
                return SERVER_IDLE_FALLBACK_SLEEP;
            }
            if (canWakeServerForLeadInputLocked(System.nanoTime())) {
                return SERVER_IDLE_WOKE_FOR_INPUT;
            }
            long deadline = System.nanoTime() + sleepMillis * 1_000_000L;
            while (singleplayerSessionActive && !lanPublished && !paused && !frozen
                    && isLeadInputActiveLocked(SoloSyncConfig.get())
                    && !canWakeServerForLeadInputLocked(System.nanoTime())
                    && !Thread.currentThread().isInterrupted()) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0L) {
                    break;
                }
                if (!awaitNanosLocked(remaining)) {
                    break;
                }
            }
            if (!isLeadInputActiveLocked(SoloSyncConfig.get())) {
                return SERVER_IDLE_FALLBACK_SLEEP;
            }
            return canWakeServerForLeadInputLocked(System.nanoTime())
                    ? SERVER_IDLE_WOKE_FOR_INPUT
                    : SERVER_IDLE_TIMED_OUT;
        } finally {
            lock.unlock();
        }
    }

    /** 当前动态目标单刻纳秒数（已反映 /tick rate 指令变更） */
    public long getTargetTickNanos() {
        return targetTickNanos;
    }

    /** 最近一次服务端刻耗时（纳秒） */
    public long getLastServerTickDurationNanos() {
        return lastServerTickDurationSnapshotNanos;
    }

    /** 当前平滑计算得到的动态前导窗口时长（纳秒） */
    public long getCurrentLeadNanos() {
        lock.lock();
        try {
            return computeLeadNanosLocked();
        } finally {
            lock.unlock();
        }
    }

    /** 当前服务端是否处于 MSPT 高负载背压状态（无锁零分配，供 LOD 策略热路径直接读取） */
    public boolean isBackpressureActive() {
        return singleplayerSessionActive
                && !lanPublished
                && EntitySyncLodPolicy.isBackpressureActive(lastServerTickDurationSnapshotNanos, targetTickNanos);
    }

    /** 累计因服务端卡顿触发的脱锁次数 */
    public long getUnlockCount() {
        return unlockCount;
    }

    /** 最近一次锁相环观测到的相位误差（纳秒，带正负号） */
    public long getLastPhaseErrorNanos() {
        return lastPhaseErrorNanos;
    }

    /** 构造当前同步遥测快照（仅在 F3 调试页或单元测试主动调用时分配对象） */
    public TelemetrySnapshot snapshotTelemetry() {
        lock.lock();
        try {
            boolean bp = singleplayerSessionActive && !lanPublished
                    && EntitySyncLodPolicy.isBackpressureActive(lastServerTickDurationNanos, targetTickNanos);
            return new TelemetrySnapshot(
                    singleplayerSessionActive,
                    isLocked(),
                    isLeadInputActive(),
                    paused,
                    frozen,
                    lanPublished,
                    bp,
                    lastTickTrackedNormalEntities,
                    lastServerTickDurationNanos,
                    targetTickNanos,
                    lastPhaseErrorNanos,
                    computeLeadNanosLocked(),
                    leadTotalTicks,
                    leadOnTimeHits,
                    unlockCount
            );
        } finally {
            lock.unlock();
        }
    }

    /**
     * 格式化单行 F3 调试遥测文本，展示锁步与前导模式、服务端 MSPT、前导窗口/准点率、相位误差、脱锁次数、LOD 实时状态与下落方块挂起数。
     */
    public String formatDebugHudLine(int heldFallingBlocks) {
        TelemetrySnapshot snap = snapshotTelemetry();
        SoloSyncConfig cfg = SoloSyncConfig.get();
        int safeHeld = Math.max(0, heldFallingBlocks);
        if (!snap.singleplayerSessionActive) {
            return String.format(Locale.ROOT, "SoloSync: MULTIPLAYER | Hold %d", safeHeld);
        }
        String state;
        if (snap.lanPublished) {
            state = "LAN-OFF";
        } else if (!cfg.tickLockstep) {
            state = "FREE";
        } else if (snap.frozen) {
            state = "FROZEN";
        } else if (snap.paused) {
            state = "PAUSED";
        } else if (snap.locked) {
            if (snap.leadInputActive) {
                double leadMs = snap.currentLeadNanos / 1_000_000.0;
                if (snap.leadTotalTicks > 0L) {
                    int hitPct = (int) Math.round(100.0 * snap.leadOnTimeHits / (double) snap.leadTotalTicks);
                    state = String.format(Locale.ROOT, "LOCKED(LEAD %.1fms %d%%)", leadMs, hitPct);
                } else {
                    state = String.format(Locale.ROOT, "LOCKED(LEAD %.1fms)", leadMs);
                }
            } else {
                state = "LOCKED";
            }
        } else {
            state = "UNLOCKED";
        }
        double mspt = snap.lastServerTickDurationNanos / 1_000_000.0;
        double targetMs = snap.targetTickNanos / 1_000_000.0;
        double phaseMs = snap.lastPhaseErrorNanos / 1_000_000.0;
        String lodDesc;
        if (!cfg.syncEntityPositionsEveryTick) {
            lodDesc = "VANILLA";
        } else if (!cfg.entitySyncLod) {
            lodDesc = "FULL";
        } else {
            long effNear = EntitySyncLodPolicy.effectiveOverloadNearBlocks(
                    snap.backpressureActive, snap.trackedNormalEntityCount, cfg.entitySyncLodDensityBudget
            );
            if (effNear < 0L) {
                lodDesc = String.format(Locale.ROOT, "FULL(N=%d)", snap.trackedNormalEntityCount);
            } else {
                long effMid = EntitySyncLodPolicy.effectiveOverloadMidBlocks(
                        snap.backpressureActive, snap.trackedNormalEntityCount, cfg.entitySyncLodDensityBudget
                );
                boolean densOver = EntitySyncLodPolicy.isDensityOverloaded(
                        snap.trackedNormalEntityCount, cfg.entitySyncLodDensityBudget
                );
                String tag = (densOver && snap.backpressureActive) ? "DENS+BP"
                        : (densOver ? "DENS" : "BP");
                lodDesc = String.format(Locale.ROOT, "%d/%d(%s N=%d)", effNear, effMid, tag, snap.trackedNormalEntityCount);
            }
        }
        return String.format(
                Locale.ROOT,
                "SoloSync: %s | MSPT %.1f/%.1fms | Phase %+.2fms | Unlocks %d | LOD %s | Hold %d",
                state, mspt, targetMs, phaseMs, snap.unlockCount, lodDesc, safeHeld
        );
    }

    /** 当前锁相锚点纳秒时间戳（未初始化时返回 0，请结合 {@link #hasServerPhaseAnchor()} 判定） */
    public long getServerPhaseAnchorNanos() {
        lock.lock();
        try {
            return hasServerPhaseAnchor ? serverPhaseAnchorNanos : 0L;
        } finally {
            lock.unlock();
        }
    }

    /** 当前是否已建立有效的纳秒锁相锚点 */
    public boolean hasServerPhaseAnchor() {
        lock.lock();
        try {
            return hasServerPhaseAnchor;
        } finally {
            lock.unlock();
        }
    }

    /** 当前已累计的服务端刻序号 */
    public long getServerTickSeq() {
        lock.lock();
        try {
            return serverTickSeq;
        } finally {
            lock.unlock();
        }
    }

    /** 当前已被客户端消费的服务端刻序号 */
    public long getConsumedServerTickSeq() {
        lock.lock();
        try {
            return consumedServerTickSeq;
        } finally {
            lock.unlock();
        }
    }

    private void unlockForLagLocked() {
        if (locked) {
            unlockCount++;
        }
        locked = false;
        hasStableSince = false;
        hasServerPhaseAnchor = false;
        lastPhaseErrorNanos = 0L;
        clearLeadStateLocked();
        microWaitedForServerSeq = -1L;
    }

    private void clearLeadStateLocked() {
        leadInputActive = false;
        leadInputArmed = false;
        leadPendingServerSeq = 0L;
        leadDispatchedTargetAnchorNanos = 0L;
        hasClientTickAnchor = false;
    }

    private boolean isLeadInputEligibleLocked(SoloSyncConfig cfg) {
        return singleplayerSessionActive
                && !lanPublished
                && cfg.tickLockstep
                && cfg.lowLatencyLeadInput
                && locked
                && !paused
                && !frozen
                && isLeadInputTickRateSupported(targetTickNanos);
    }

    private boolean isLeadInputActiveLocked(SoloSyncConfig cfg) {
        return leadInputActive && isLeadInputEligibleLocked(cfg);
    }

    private static boolean isLeadInputTickRateSupported(long tickNanos) {
        return tickNanos >= LEAD_INPUT_MIN_TICK_NANOS && tickNanos <= LEAD_INPUT_MAX_TICK_NANOS;
    }

    private boolean canWakeServerForLeadInputLocked(long nowNanos) {
        if (clientInputSeq <= serverTickSeq) {
            return false;
        }
        if (hasLastServerTickStart) {
            long minInterval = (targetTickNanos * 55L) / 100L;
            if ((nowNanos - lastServerTickStartNanos) < minInterval) {
                return false;
            }
        }
        return true;
    }

    private void updateLeadInputStateLocked(SoloSyncConfig cfg, boolean isFrozen) {
        if (isFrozen || !isLeadInputEligibleLocked(cfg)) {
            if (leadInputActive) {
                consumedServerTickSeq = Math.max(consumedServerTickSeq, serverTickSeq);
            }
            clearLeadStateLocked();
            return;
        }
        if (!leadInputActive && !leadInputArmed) {
            leadInputArmed = true;
        }
    }

    private void updateEmaServerMsptLocked(long durationNanos) {
        if (!hasEmaServerMspt) {
            emaServerMsptNanos = Math.min(durationNanos, targetTickNanos / 2L);
            emaServerMsptDevNanos = Math.max(200_000L, emaServerMsptNanos / 8L);
            hasEmaServerMspt = true;
            return;
        }
        // 对单次偶发 GC 尖峰施加步幅钳制，避免 1 次 15 ms 毛刺把后续稳态前导窗口长期拉大
        long clampedSample = Math.min(durationNanos, emaServerMsptNanos + 4_000_000L);
        long err = Math.min(Math.abs(durationNanos - emaServerMsptNanos), 3_000_000L);
        emaServerMsptNanos = (emaServerMsptNanos * 85L + clampedSample * 15L) / 100L;
        emaServerMsptDevNanos = (emaServerMsptDevNanos * 85L + err * 15L) / 100L;
    }

    private long computeLeadNanosLocked() {
        long raw = emaServerMsptNanos + (emaServerMsptDevNanos * 2L) + LEAD_SAFETY_MARGIN_NANOS;
        long maxLead = Math.min(MAX_LEAD_NANOS, (targetTickNanos * 45L) / 100L);
        long minLead = Math.min(MIN_LEAD_NANOS, maxLead);
        return Math.max(minLead, Math.min(maxLead, raw));
    }

    private long resolveNextClientTickTargetLocked(long nowNanos) {
        if (hasClientTickAnchor) {
            return clientTickAnchorNanos + targetTickNanos;
        }
        if (hasServerPhaseAnchor) {
            return serverPhaseAnchorNanos + targetTickNanos;
        }
        if (hasLastServerTickEnd) {
            return lastServerTickEndNanos + targetTickNanos;
        }
        return nowNanos + targetTickNanos;
    }

    private void advancePhaseAnchorLocked(long nowNanos) {
        if (!hasServerPhaseAnchor || targetTickNanos <= 0L) {
            serverPhaseAnchorNanos = nowNanos;
            hasServerPhaseAnchor = true;
            return;
        }
        long expected = serverPhaseAnchorNanos + targetTickNanos;
        long error = nowNanos - expected;
        if (Math.abs(error) > targetTickNanos / 2L) {
            serverPhaseAnchorNanos = nowNanos;
            lastPhaseErrorNanos = 0L;
            return;
        }
        lastPhaseErrorNanos = error;
        long updated = expected + (long) (error * PHASE_PLL_ALPHA);
        serverPhaseAnchorNanos = (nowNanos - updated) >= 0L ? updated : nowNanos;
    }

    private float computeAlignedPhaseLocked(SoloSyncConfig cfg, long nowNanos) {
        if (!cfg.nanosecondPhaseLockedTimer || !hasServerPhaseAnchor || targetTickNanos <= 0L) {
            return 0.0f;
        }
        long elapsed = Math.max(0L, nowNanos - serverPhaseAnchorNanos);
        return PartialTickCalculator.clampPartialTick((float) ((double) elapsed / (double) targetTickNanos));
    }

    private float computeHoldPhaseLocked(SoloSyncConfig cfg, long nowNanos) {
        if (!cfg.nanosecondPhaseLockedTimer || !hasServerPhaseAnchor || targetTickNanos <= 0L) {
            return PartialTickCalculator.MAX_PARTIAL_TICK;
        }
        long elapsed = Math.max(0L, nowNanos - serverPhaseAnchorNanos);
        float natural = PartialTickCalculator.clampPartialTick((float) ((double) elapsed / (double) targetTickNanos));
        return natural >= HOLD_NATURAL_PHASE_MIN ? natural : PartialTickCalculator.MAX_PARTIAL_TICK;
    }

    private void updateTickRateLocked(long currentTargetTickNanos, boolean isFrozen) {
        if (currentTargetTickNanos > 0L && this.targetTickNanos != currentTargetTickNanos) {
            this.targetTickNanos = currentTargetTickNanos;
            this.hasServerPhaseAnchor = false;
            this.hasClientTickAnchor = false;
            if (!isLeadInputTickRateSupported(currentTargetTickNanos)) {
                clearLeadStateLocked();
            }
        }
        if (this.frozen != isFrozen) {
            this.frozen = isFrozen;
            if (isFrozen) {
                this.locked = false;
                this.hasStableSince = false;
                this.hasServerPhaseAnchor = false;
                clearLeadStateLocked();
            }
            stateChanged.signalAll();
        }
    }

    /**
     * 在已持有 {@link #lock} 的前提下执行纳秒级有限等待，被中断时恢复中断标志并返回 false。
     */
    private boolean awaitNanosLocked(long nanos) {
        if (nanos <= 0L) {
            return true;
        }
        try {
            stateChanged.awaitNanos(nanos);
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
