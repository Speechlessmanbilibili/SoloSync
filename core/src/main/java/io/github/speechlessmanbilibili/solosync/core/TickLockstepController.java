package io.github.speechlessmanbilibili.solosync.core;

import java.util.Locale;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 单人模式客户端与内置服务端交替锁步控制器。
 *
 * <p>核心目标：
 * <ul>
 *   <li>在内置服务端运行稳定时，让服务端与客户端严格按“服务端 1 刻、客户端 1 刻”交替推进，消除双线程相位漂移与拍频抖动。</li>
 *   <li>维护低阻尼纳秒级锁相锚点（Phase-Locked Loop），跨刻边界连续对齐客户端局部刻，彻底消除 75Hz、90FPS、144Hz、165Hz 与 240Hz 等非 20 整倍刷新率上的速度锯齿，同时默认避免渲染线程硬阻塞。</li>
 *   <li>在服务端等待客户端时返回实际等待纳秒数，供内置服务端补偿 {@code nextTickTimeNanos}，隔断客户端短卡顿向服务端追刻的反向传播。</li>
 *   <li>动态跟随服务端当前目标刻长，完整兼容 /tick rate、/tick freeze 与 /tick sprint，并在卡顿、暂停、局域网公开或退出世界时立即释放，彻底杜绝死锁与空转。</li>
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

    /** 锁相环低阻尼跟踪系数：平滑吸收 1～3 毫秒服务端执行抖动，不跟随瞬时毛刺跳变 */
    private static final double PHASE_PLL_ALPHA = 0.15;

    /** HOLD_AT_END 阶段接受自然连续相位的最低阈值，低于该值说明时钟存在异常偏移，直接钳制到刻尾防倒退 */
    private static final float HOLD_NATURAL_PHASE_MIN = 0.85f;

    /** 服务端单刻最长补偿客户端等待的时间上限（纳秒），避免极端场景下过度推迟服务端调度 */
    public static final long MAX_SERVER_CLOCK_COMPENSATION_NANOS = 250_000_000L;

    /** 实验性超低延迟模式允许的最高服务端单刻耗时阈值（8 毫秒），达到或超过该值时立即平滑回退标准锁步 */
    public static final long ULTRA_LOW_LATENCY_MAX_MSPT_NANOS = 8_000_000L;

    /** 实验性超低延迟模式下客户端在 tick 末尾等待服务端同刻回传的最大预算（10 毫秒），防止帧时间尖峰 */
    private static final long ULTRA_LOW_LATENCY_CLIENT_WAIT_NANOS = 10_000_000L;

    /** 服务端连续低于超低延迟阈值的刻数（20 刻 = 1 秒）达到该值才进入待激活态，避免临界负载来回震荡 */
    private static final int ULTRA_LOW_LATENCY_STABLE_TICKS = 20;

    /** 实验性超低延迟模式允许的最小单刻目标时长（20 毫秒 = 50 TPS） */
    public static final long ULTRA_LOW_LATENCY_MIN_TICK_NANOS = 20_000_000L;

    /** 实验性超低延迟模式允许的最大单刻目标时长（100 毫秒 = 10 TPS，避免与 200ms 服务端等待上限冲突） */
    public static final long ULTRA_LOW_LATENCY_MAX_TICK_NANOS = 100_000_000L;

    /** 1.12.2 服务端空闲等待结果：已退出超低延迟模式，调用方应回退原版 Thread.sleep */
    public static final int SERVER_IDLE_FALLBACK_SLEEP = -1;

    /** 1.12.2 服务端空闲等待结果：等待满原定睡眠时长自然到期 */
    public static final int SERVER_IDLE_TIMED_OUT = 0;

    /** 1.12.2 服务端空闲等待结果：收到客户端新输入被提前唤醒 */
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
        /** 锁步触发消费服务端新刻，将客户端局部刻对齐至 {@link ClientTickSchedule#targetPartialTick}（纳秒锁相开启时为连续余量，否则为 0） */
        RESET_TO_ZERO,
        /** 锁步跳过早到的冗余客户端刻，将局部刻保持在 {@link ClientTickSchedule#targetPartialTick}（自然刻尾或 0.9999）以防画面倒退跳变 */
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
        public final boolean paused;
        public final boolean frozen;
        public final boolean lanPublished;
        public final boolean backpressureActive;
        public final long lastServerTickDurationNanos;
        public final long targetTickNanos;
        public final long lastPhaseErrorNanos;
        public final long unlockCount;

        public TelemetrySnapshot(boolean singleplayerSessionActive,
                                 boolean locked,
                                 boolean paused,
                                 boolean frozen,
                                 boolean lanPublished,
                                 boolean backpressureActive,
                                 long lastServerTickDurationNanos,
                                 long targetTickNanos,
                                 long lastPhaseErrorNanos,
                                 long unlockCount) {
            this.singleplayerSessionActive = singleplayerSessionActive;
            this.locked = locked;
            this.paused = paused;
            this.frozen = frozen;
            this.lanPublished = lanPublished;
            this.backpressureActive = backpressureActive;
            this.lastServerTickDurationNanos = lastServerTickDurationNanos;
            this.targetTickNanos = targetTickNanos;
            this.lastPhaseErrorNanos = lastPhaseErrorNanos;
            this.unlockCount = unlockCount;
        }
    }

    /** 使用 ReentrantLock + Condition.awaitNanos 替代 Object.wait(ms, ns)，规避 Windows 下非零纳秒进位 1 毫秒的抖动 */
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
    private volatile boolean ultraLowLatencyActive = false;
    private volatile long volatileClientInputSeq = 0L;
    private volatile long volatileServerTickSeq = 0L;
    private volatile long volatileLastServerTickStartNanos = 0L;
    private volatile boolean hasVolatileLastServerTickStart = false;
    private volatile Thread serverThread = null;

    private long serverTickSeq = 0L;
    private long consumedServerTickSeq = 0L;
    private long clientInputSeq = 0L;
    private boolean ultraLowLatencyArmed = false;
    private int ultraLowLatencyGoodTicks = 0;
    private long lastUltraLowLatencyRoundtripNanos = 0L;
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
            ultraLowLatencyActive = false;
            ultraLowLatencyArmed = false;
            ultraLowLatencyGoodTicks = 0;
            lastUltraLowLatencyRoundtripNanos = 0L;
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
            ultraLowLatencyActive = false;
            ultraLowLatencyArmed = false;
            ultraLowLatencyGoodTicks = 0;
            clientInputSeq = 0L;
            volatileClientInputSeq = 0L;
            volatileServerTickSeq = 0L;
            volatileLastServerTickStartNanos = 0L;
            hasVolatileLastServerTickStart = false;
            lastUltraLowLatencyRoundtripNanos = 0L;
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
                this.ultraLowLatencyActive = false;
                this.ultraLowLatencyArmed = false;
                this.ultraLowLatencyGoodTicks = 0;
                this.lastUltraLowLatencyRoundtripNanos = 0L;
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
                ultraLowLatencyActive = false;
                ultraLowLatencyArmed = false;
                ultraLowLatencyGoodTicks = 0;
                lastUltraLowLatencyRoundtripNanos = 0L;
                microWaitedForServerSeq = -1L;
            } else {
                // 取消暂停后重置间隔与锁相基准，避免把暂停时长误判为服务端卡顿
                hasPrevServerTickStart = false;
                lastServerTickEndNanos = nowNanos;
                hasLastServerTickEnd = true;
                serverPhaseAnchorNanos = nowNanos;
                hasServerPhaseAnchor = true;
                consumedServerTickSeq = serverTickSeq;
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
     * 在内置服务端即将执行新一刻前调用。
     * 锁步生效且允许阻塞时，等待客户端消费完上一服务端刻，并将实际等待耗时从本刻起始基准中剥离。
     *
     * @return 本次因等待客户端而实际消耗的纳秒数（已按 {@link #MAX_SERVER_CLOCK_COMPENSATION_NANOS} 封顶），
     *         供内置服务端同步补偿 {@code nextTickTimeNanos}，防止客户端短卡顿引发服务端追刻暴走。
     */
    public long beforeServerTick(long nowNanos, long currentTargetTickNanos, boolean isFrozen, boolean allowWait) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        lock.lock();
        try {
            serverThread = Thread.currentThread();
            updateTickRateLocked(currentTargetTickNanos, isFrozen);
            if (!singleplayerSessionActive || lanPublished || !cfg.tickLockstep || paused || isFrozen) {
                lastServerTickStartNanos = nowNanos;
                hasLastServerTickStart = true;
                lastServerWaitNanos = 0L;
                return 0L;
            }

            long waitedNanos = 0L;
            if (allowWait && locked && shouldServerWaitLocked(cfg)) {
                long waitStart = System.nanoTime();
                long maxWaitNanos = Math.min(Math.max(targetTickNanos * 2L, 80_000_000L), MAX_SERVER_WAIT_NANOS);
                long deadline = waitStart + maxWaitNanos;
                while (singleplayerSessionActive && !lanPublished && SoloSyncConfig.get().tickLockstep
                        && locked && !paused && !frozen
                        && shouldServerWaitLocked(SoloSyncConfig.get())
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
     * 统计本刻耗时与连续稳定时长，更新低阻尼锁相锚点，决定维持锁步、脱锁或重新上锁，并立即通知客户端。
     */
    public void afterServerTick(long nowNanos, long currentTargetTickNanos, boolean isFrozen) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        lock.lock();
        try {
            updateTickRateLocked(currentTargetTickNanos, isFrozen);
            if (!singleplayerSessionActive) {
                return;
            }

            long start = hasLastServerTickStart ? lastServerTickStartNanos : nowNanos;
            long duration = Math.max(0L, nowNanos - start);
            lastServerTickDurationNanos = duration;
            lastServerTickDurationSnapshotNanos = duration;
            lastServerTickEndNanos = nowNanos;
            hasLastServerTickEnd = true;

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
            } else if (paused) {
                // 玩家在服务端执行刻中途按下暂停时保留已有锁步与稳定累计，仅清空间隔与锁相锚点，防止取消暂停后再等 3 秒
                hasPrevServerTickStart = false;
                hasServerPhaseAnchor = false;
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
                } else {
                    advancePhaseAnchorLocked(nowNanos);
                }
            }

            serverTickSeq++;
            volatileServerTickSeq = serverTickSeq;
            updateUltraLowLatencyStateLocked(cfg, duration, isFrozen);
            stateChanged.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /**
     * 客户端在每帧尝试执行逻辑刻之前调用（兼容旧式单刻判定入口）。
     * 若锁步激活且客户端跑在服务端前面，则短暂等待服务端出刻；超时卡顿时自动脱锁并放行客户端。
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

            // 客户端已经等满时间窗但服务端仍未产出新一刻：在允许脱锁模式下立刻脱锁并放行渲染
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
     * 客户端完成一次逻辑刻后调用，单步递进已消费服务端刻序号并立即通知服务端推进下一刻。
     */
    public void afterClientTick() {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        lock.lock();
        try {
            if (!singleplayerSessionActive) {
                return;
            }
            if (consumedServerTickSeq < serverTickSeq) {
                consumedServerTickSeq++;
                // 待客户端消费完最新服务端刻的周期边界再正式激活超低延迟模式，避免激活首刻 1～2ms 内触发瞬时双刻超速
                if (ultraLowLatencyArmed && consumedServerTickSeq == serverTickSeq
                        && !lanPublished && locked && !paused && !frozen
                        && cfg.tickLockstep && cfg.ultraLowLatencyLockstep
                        && isUltraLowLatencyTickRateSupported(targetTickNanos)) {
                    ultraLowLatencyArmed = false;
                    clientInputSeq = serverTickSeq;
                    volatileClientInputSeq = clientInputSeq;
                    ultraLowLatencyActive = true;
                }
                stateChanged.signalAll();
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * 计算锁步模式下当前帧应当执行的客户端刻次数以及客户端局部刻计时器相位同步策略。
     *
     * <p>核心相位对齐机制：
     * <ul>
     *   <li>当服务端产出新一刻时，立刻安排 1 次客户端刻并指令客户端计时器对齐到锁相连续余量
     *       （{@code (nowNanos - serverPhaseAnchorNanos) / targetTickNanos}），跨刻边界速度导数严格连续，
     *       彻底消除 75Hz、90FPS、144Hz、165Hz 与 240Hz 等刷新率上的周期性速度锯齿。</li>
     *   <li>当客户端计时器提前满刻但服务端距上次出刻尚在健康刻长内时，在默认纳秒锁相与允许脱锁模式下
     *       <b>不阻塞渲染线程</b>，而是将局部刻平滑保持在自然刻尾（或 0.9999）继续流畅渲染，保障 1% Low 帧时间稳定。</li>
     *   <li>仅当服务端距上次出刻真实超过动态卡顿阈值（默认目标刻长 1.45 倍）时，才在允许脱锁模式下立刻脱锁放行。</li>
     * </ul>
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

            // 实验性超低延迟同刻往返模式：由客户端按原生 20 TPS 节拍先行采输入发包，刻末唤醒服务端同刻算完并在渲染前排包
            if (isUltraLowLatencyActiveLocked(cfg)) {
                return ClientTickSchedule.keep(vanillaTicks > 0 ? 1 : 0);
            }

            long pendingServerTicks = serverTickSeq - consumedServerTickSeq;
            if (pendingServerTicks > 0L) {
                if (pendingServerTicks > MAX_PENDING_BACKLOG) {
                    consumedServerTickSeq = serverTickSeq - 1L;
                    // 大幅积压快进后重新锚定相位基准，防止目标余量长期卡在 0.9999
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
            // 开启纳秒锁相且允许脱锁时，默认不阻塞渲染线程以守住高刷屏 1% Low；严格锁步或关闭锁相时沿用有限等待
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

    /** 当前动态目标单刻纳秒数（已反映 /tick rate 指令变更） */
    public long getTargetTickNanos() {
        return targetTickNanos;
    }

    /** 最近一次服务端刻耗时（纳秒） */
    public long getLastServerTickDurationNanos() {
        return lastServerTickDurationSnapshotNanos;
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
                    paused,
                    frozen,
                    lanPublished,
                    bp,
                    lastServerTickDurationNanos,
                    targetTickNanos,
                    lastPhaseErrorNanos,
                    unlockCount
            );
        } finally {
            lock.unlock();
        }
    }

    /**
     * 格式化单行 F3 调试遥测文本，展示锁步状态、服务端 MSPT、锁相误差、脱锁次数、LOD 有效距离与下落方块挂起数。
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
            state = isUltraLowLatencyActive() ? "LOCKED(ULL)" : "LOCKED";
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
            long effNear = EntitySyncLodPolicy.effectiveNearBlocks(cfg.entitySyncLodNearBlocks, snap.backpressureActive);
            long effMid = EntitySyncLodPolicy.effectiveMidBlocks(
                    cfg.entitySyncLodNearBlocks, cfg.entitySyncLodMidBlocks, snap.backpressureActive
            );
            lodDesc = snap.backpressureActive ? (effNear + "/" + effMid + "(BP)") : (effNear + "/" + effMid);
        }
        return String.format(
                Locale.ROOT,
                "SoloSync: %s | MSPT %.1f/%.1fms | Phase %+.2fms | Unlocks %d | LOD %s | Hold %d",
                state, mspt, targetMs, phaseMs, snap.unlockCount, lodDesc, safeHeld
        );
    }

    private void unlockForLagLocked() {
        if (locked) {
            unlockCount++;
        }
        locked = false;
        hasStableSince = false;
        hasServerPhaseAnchor = false;
        lastPhaseErrorNanos = 0L;
        ultraLowLatencyActive = false;
        ultraLowLatencyArmed = false;
        ultraLowLatencyGoodTicks = 0;
        lastUltraLowLatencyRoundtripNanos = 0L;
        microWaitedForServerSeq = -1L;
    }

    /**
     * 查询实验性超低延迟同刻往返模式当前是否已实际激活（需配置开启、处于单人稳态锁步且服务端近期 MSPT 低于 8ms）。
     */
    public boolean isUltraLowLatencyActive() {
        return ultraLowLatencyActive && isLocked() && SoloSyncConfig.get().ultraLowLatencyLockstep;
    }

    /**
     * 无锁快速判定客户端是否已在超低延迟模式下发出新输入并请求服务端立即执行本刻（默认采用系统单调时钟）。
     */
    public boolean isUltraLowLatencyServerTickRequested() {
        return isUltraLowLatencyServerTickRequested(System.nanoTime());
    }

    /**
     * 无锁快速判定客户端是否已在超低延迟模式下发出新输入并请求服务端立即执行本刻，供服务端空闲等待循环提前唤醒。
     * 同时施加 60% 目标刻长的最小间隔防超速护栏，彻底杜绝异常时钟跳动或模式切换引发的 >20 TPS 瞬时双刻。
     */
    public boolean isUltraLowLatencyServerTickRequested(long nowNanos) {
        if (!isUltraLowLatencyActive() || volatileClientInputSeq <= volatileServerTickSeq) {
            return false;
        }
        if (hasVolatileLastServerTickStart) {
            long minInterval = (targetTickNanos * 3L) / 5L;
            if ((nowNanos - volatileLastServerTickStartNanos) < minInterval) {
                return false;
            }
        }
        return true;
    }

    /**
     * 最近一次超低延迟同刻往返耗时（纳秒，未激活或超时回退时为 0）。
     */
    public long getLastUltraLowLatencyRoundtripNanos() {
        lock.lock();
        try {
            return lastUltraLowLatencyRoundtripNanos;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 客户端在执行完逻辑刻并完成 C2S 本地通道栅栏后调用：
     * 若超低延迟模式已激活，立即唤醒内置服务端执行本刻并在 10ms 安全预算内等待回传；
     * 若成功等到服务端产出新刻则返回 true（调用方立即排空 S2C 队列并在同帧渲染）；
     * 若超时则自动平滑回退标准锁步并将已消费序号对齐至在途服务端刻防止次帧连跑双刻，绝不阻塞高刷渲染；未激活时退化为常规 {@link #afterClientTick()}。
     */
    public boolean signalClientInputAndAwaitServer(long nowNanos, boolean allowWait) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        lock.lock();
        try {
            if (!singleplayerSessionActive) {
                return false;
            }
            if (!isUltraLowLatencyActiveLocked(cfg)) {
                if (consumedServerTickSeq < serverTickSeq) {
                    consumedServerTickSeq++;
                    if (ultraLowLatencyArmed && consumedServerTickSeq == serverTickSeq
                            && !lanPublished && locked && !paused && !frozen
                            && cfg.tickLockstep && cfg.ultraLowLatencyLockstep
                            && isUltraLowLatencyTickRateSupported(targetTickNanos)) {
                        ultraLowLatencyArmed = false;
                        clientInputSeq = serverTickSeq;
                        volatileClientInputSeq = clientInputSeq;
                        ultraLowLatencyActive = true;
                    }
                    stateChanged.signalAll();
                }
                return false;
            }

            long targetSeq = serverTickSeq + 1L;
            if (clientInputSeq < targetSeq) {
                clientInputSeq = targetSeq;
                volatileClientInputSeq = clientInputSeq;
            }
            stateChanged.signalAll();
            Thread st = this.serverThread;
            if (st != null) {
                LockSupport.unpark(st);
            }

            if (allowWait) {
                long waitStart = System.nanoTime();
                long deadline = waitStart + ULTRA_LOW_LATENCY_CLIENT_WAIT_NANOS;
                while (singleplayerSessionActive && !lanPublished && SoloSyncConfig.get().tickLockstep
                        && isUltraLowLatencyActiveLocked(SoloSyncConfig.get())
                        && locked && !paused && !frozen
                        && serverTickSeq < targetSeq
                        && !Thread.currentThread().isInterrupted()) {
                    long remaining = deadline - System.nanoTime();
                    if (remaining <= 0L) {
                        break;
                    }
                    if (!awaitNanosLocked(remaining)) {
                        break;
                    }
                }
                if (serverTickSeq >= targetSeq) {
                    consumedServerTickSeq = serverTickSeq;
                    lastUltraLowLatencyRoundtripNanos = Math.max(0L, System.nanoTime() - waitStart);
                    return true;
                }
                // 服务端未能在 10ms 预算内回传：平滑降级至标准锁步并预对齐在途 targetSeq 与相位锚点，避免数毫秒后客户端连跑双刻与回弹
                ultraLowLatencyActive = false;
                ultraLowLatencyArmed = false;
                ultraLowLatencyGoodTicks = 0;
                lastUltraLowLatencyRoundtripNanos = 0L;
                consumedServerTickSeq = Math.max(consumedServerTickSeq, targetSeq);
                serverPhaseAnchorNanos = nowNanos + Math.max(0L, System.nanoTime() - waitStart);
                hasServerPhaseAnchor = true;
                stateChanged.signalAll();
                return false;
            }

            if (serverTickSeq >= targetSeq) {
                consumedServerTickSeq = serverTickSeq;
                return true;
            }
            return false;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 供 1.12.2 服务端主循环替代固定 Thread.sleep：在超低延迟模式下可被客户端新输入立即打断唤醒。
     *
     * @return {@link #SERVER_IDLE_WOKE_FOR_INPUT} 表示收到客户端新输入提前唤醒，
     *         {@link #SERVER_IDLE_TIMED_OUT} 表示常规等待期满，
     *         {@link #SERVER_IDLE_FALLBACK_SLEEP} 表示持锁时已退出超低延迟模式，调用方应执行原版 Thread.sleep
     */
    public int waitServerIdleOrClientInput(long sleepMillis) {
        if (sleepMillis <= 0L) {
            return SERVER_IDLE_TIMED_OUT;
        }
        SoloSyncConfig cfg = SoloSyncConfig.get();
        lock.lock();
        try {
            serverThread = Thread.currentThread();
            if (!isUltraLowLatencyActiveLocked(cfg)) {
                return SERVER_IDLE_FALLBACK_SLEEP;
            }
            if (clientInputSeq > serverTickSeq) {
                return SERVER_IDLE_WOKE_FOR_INPUT;
            }
            long deadline = System.nanoTime() + sleepMillis * 1_000_000L;
            while (singleplayerSessionActive && !lanPublished && !paused && !frozen
                    && isUltraLowLatencyActiveLocked(SoloSyncConfig.get())
                    && clientInputSeq <= serverTickSeq
                    && !Thread.currentThread().isInterrupted()) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0L) {
                    break;
                }
                if (!awaitNanosLocked(remaining)) {
                    break;
                }
            }
            if (!isUltraLowLatencyActiveLocked(SoloSyncConfig.get())) {
                return SERVER_IDLE_FALLBACK_SLEEP;
            }
            return clientInputSeq > serverTickSeq ? SERVER_IDLE_WOKE_FOR_INPUT : SERVER_IDLE_TIMED_OUT;
        } finally {
            lock.unlock();
        }
    }

    private boolean isUltraLowLatencyActiveLocked(SoloSyncConfig cfg) {
        return ultraLowLatencyActive
                && singleplayerSessionActive
                && !lanPublished
                && cfg.tickLockstep
                && cfg.ultraLowLatencyLockstep
                && locked
                && !paused
                && !frozen
                && isUltraLowLatencyTickRateSupported(targetTickNanos);
    }

    private static boolean isUltraLowLatencyTickRateSupported(long tickNanos) {
        return tickNanos >= ULTRA_LOW_LATENCY_MIN_TICK_NANOS && tickNanos <= ULTRA_LOW_LATENCY_MAX_TICK_NANOS;
    }

    private boolean shouldServerWaitLocked(SoloSyncConfig cfg) {
        if (isUltraLowLatencyActiveLocked(cfg)) {
            return clientInputSeq <= serverTickSeq;
        }
        return serverTickSeq > consumedServerTickSeq;
    }

    private void updateUltraLowLatencyStateLocked(SoloSyncConfig cfg, long durationNanos, boolean isFrozen) {
        if (!cfg.tickLockstep || !cfg.ultraLowLatencyLockstep || !locked || paused || isFrozen || lanPublished
                || !isUltraLowLatencyTickRateSupported(targetTickNanos)) {
            ultraLowLatencyActive = false;
            ultraLowLatencyArmed = false;
            ultraLowLatencyGoodTicks = 0;
            lastUltraLowLatencyRoundtripNanos = 0L;
            return;
        }
        long thresholdNanos = Math.min(ULTRA_LOW_LATENCY_MAX_MSPT_NANOS, Math.max(1_000_000L, targetTickNanos / 4L));
        if (durationNanos >= thresholdNanos) {
            if (ultraLowLatencyActive) {
                // 从超低延迟降级回标准锁步时将已消费序号对齐至当前刻，避免骤然积压追刻
                consumedServerTickSeq = Math.max(consumedServerTickSeq, serverTickSeq);
            }
            ultraLowLatencyActive = false;
            ultraLowLatencyArmed = false;
            ultraLowLatencyGoodTicks = 0;
            lastUltraLowLatencyRoundtripNanos = 0L;
            return;
        }
        if (!ultraLowLatencyActive && !ultraLowLatencyArmed) {
            ultraLowLatencyGoodTicks++;
            if (ultraLowLatencyGoodTicks >= ULTRA_LOW_LATENCY_STABLE_TICKS) {
                // 先进入待激活态，交由下一刻客户端消费完毕后的 afterClientTick 周期边界正式切换，消除激活首刻瞬时双刻超速
                ultraLowLatencyArmed = true;
            }
        }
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

    private void advancePhaseAnchorLocked(long nowNanos) {
        if (!hasServerPhaseAnchor || targetTickNanos <= 0L) {
            serverPhaseAnchorNanos = nowNanos;
            hasServerPhaseAnchor = true;
            return;
        }
        long expected = serverPhaseAnchorNanos + targetTickNanos;
        long error = nowNanos - expected;
        if (Math.abs(error) > targetTickNanos / 2L) {
            // 相位偏移过大（例如切换维度、长暂停恢复或 /tick rate 突变）时直接重锚并清零误差遥测
            serverPhaseAnchorNanos = nowNanos;
            lastPhaseErrorNanos = 0L;
            return;
        }
        lastPhaseErrorNanos = error;
        long updated = expected + (long) (error * PHASE_PLL_ALPHA);
        // 锚点不得超前于当前真实时间，确保客户端立即消费时计算出的局部刻恒为非负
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
            // 目标刻速变更（如 /tick rate）时重置相位锚点以立即贴合新节拍
            this.hasServerPhaseAnchor = false;
            if (!isUltraLowLatencyTickRateSupported(currentTargetTickNanos)) {
                this.ultraLowLatencyActive = false;
                this.ultraLowLatencyArmed = false;
                this.ultraLowLatencyGoodTicks = 0;
                this.lastUltraLowLatencyRoundtripNanos = 0L;
            }
        }
        if (this.frozen != isFrozen) {
            this.frozen = isFrozen;
            if (isFrozen) {
                this.locked = false;
                this.hasStableSince = false;
                this.hasServerPhaseAnchor = false;
                this.ultraLowLatencyActive = false;
                this.ultraLowLatencyArmed = false;
                this.ultraLowLatencyGoodTicks = 0;
                this.lastUltraLowLatencyRoundtripNanos = 0L;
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
