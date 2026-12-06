package io.github.speechlessmanbilibili.solosync.core;

/**
 * 单人模式客户端与内置服务端交替锁步控制器。
 *
 * <p>核心目标：
 * <ul>
 *   <li>在内置服务端运行稳定时，让服务端与客户端严格按“服务端 1 刻、客户端 1 刻”交替推进，消除双线程相位漂移与拍频抖动。</li>
 *   <li>动态跟随服务端当前目标刻长，完整兼容 /tick rate 与 /tick freeze 等刻速指令。</li>
 *   <li>当服务端刻耗时超出目标刻速发生卡顿时，按配置立刻脱锁放行客户端渲染，避免掉帧与视角卡滞。待服务端连续稳定达到设定秒数（默认 3 秒）后再自动重新进入锁步。</li>
 *   <li>所有等待操作均带有明确安全超时与中断响应，且在暂停、冻结或退出世界时立即释放，彻底杜绝死锁与空转。</li>
 * </ul>
 */
public final class TickLockstepController {

    /** 判定单刻卡顿的宽容倍率，高于目标刻长 1.15 倍即认为服务端跟不上目标 TPS */
    private static final double LAG_DURATION_RATIO = 1.15;

    /** 判定两次刻间隔异常偏长的宽容倍率 */
    private static final double LAG_INTERVAL_RATIO = 1.45;

    /** 服务端等待客户端消费上一刻的最大安全阻塞时长（纳秒），防极端情况下死锁 */
    private static final long MAX_SERVER_WAIT_NANOS = 200_000_000L;

    /** 脱锁开启时客户端等待服务端出刻的极短微等待上限（纳秒），仅在服务端理论出刻前夕触发一次 */
    private static final long MAX_PHASE_MICRO_WAIT_NANOS = 3_000_000L;

    /** 距离理论服务端出刻时刻小于此提前量时，才启用极短微等待以实现同帧咬合 */
    private static final long IMMINENT_TICK_LEAD_NANOS = 4_000_000L;

    /** 脱锁开启时旧式 beforeClientTick 直接等待的最大窗口（纳秒） */
    private static final long MAX_CLIENT_WAIT_WHEN_UNLOCKABLE_NANOS = 12_000_000L;

    /** 脱锁关闭时客户端等待服务端的最大安全上限（纳秒） */
    private static final long MAX_CLIENT_WAIT_STRICT_NANOS = 150_000_000L;

    /** 客户端长时间卡顿后允许保留的未消费服务端刻积压上限，超过则直接快进对齐最新刻 */
    private static final long MAX_PENDING_BACKLOG = 4L;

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
        /** 锁步触发消费服务端新刻，将客户端计时器余刻归零并同步当前毫秒基准 */
        RESET_TO_ZERO,
        /** 锁步跳过早到的冗余客户端刻，将局部刻钳制在刻尾（0.9999）以防画面倒退跳变 */
        HOLD_AT_END
    }

    /** 锁步模式下单帧客户端逻辑刻数量与计时器相位协同决策 */
    public static final class ClientTickSchedule {
        public final int tickCount;
        public final TimerPhaseAction phaseAction;

        public ClientTickSchedule(int tickCount, TimerPhaseAction phaseAction) {
            this.tickCount = tickCount;
            this.phaseAction = phaseAction;
        }

        public static ClientTickSchedule keep(int tickCount) {
            return new ClientTickSchedule(tickCount, TimerPhaseAction.KEEP);
        }

        public static ClientTickSchedule resetToZero() {
            return new ClientTickSchedule(1, TimerPhaseAction.RESET_TO_ZERO);
        }

        public static ClientTickSchedule holdAtEnd() {
            return new ClientTickSchedule(0, TimerPhaseAction.HOLD_AT_END);
        }
    }

    private final Object lock = new Object();

    private volatile boolean singleplayerSessionActive = false;
    private volatile boolean lanPublished = false;
    private volatile boolean locked = false;
    private volatile boolean paused = false;
    private volatile boolean frozen = false;
    private volatile long targetTickNanos = SoloSyncConstants.DEFAULT_NANOS_PER_TICK;

    private long serverTickSeq = 0L;
    private long consumedServerTickSeq = 0L;
    private long lastServerTickStartNanos = -1L;
    private long prevServerTickStartNanos = -1L;
    private long lastServerTickEndNanos = -1L;
    private long lastServerTickDurationNanos = 0L;
    private long stableSinceNanos = -1L;
    private long microWaitedForServerSeq = -1L;

    public static TickLockstepController getInstance() {
        return GLOBAL;
    }

    /**
     * 启动新的单人本地会话并清空旧状态。
     * 初始先进入稳定观察窗口，待服务端稳定后再锁定，防止世界刚加载的卡顿尖峰触发抖动。
     */
    public void beginSingleplayerSession(long nowNanos) {
        synchronized (lock) {
            singleplayerSessionActive = true;
            lanPublished = false;
            locked = false;
            paused = false;
            frozen = false;
            targetTickNanos = SoloSyncConstants.DEFAULT_NANOS_PER_TICK;
            serverTickSeq = 0L;
            consumedServerTickSeq = 0L;
            lastServerTickStartNanos = -1L;
            prevServerTickStartNanos = -1L;
            lastServerTickEndNanos = -1L;
            lastServerTickDurationNanos = 0L;
            stableSinceNanos = nowNanos;
            microWaitedForServerSeq = -1L;
            lock.notifyAll();
        }
    }

    /**
     * 结束单人会话并立即唤醒全部可能处于等待状态的线程。
     */
    public void endSingleplayerSession() {
        synchronized (lock) {
            singleplayerSessionActive = false;
            lanPublished = false;
            locked = false;
            paused = false;
            frozen = false;
            stableSinceNanos = -1L;
            lastServerTickStartNanos = -1L;
            prevServerTickStartNanos = -1L;
            lastServerTickEndNanos = -1L;
            microWaitedForServerSeq = -1L;
            lock.notifyAll();
        }
    }

    /**
     * 更新内置服务端是否已对局域网公开的状态。
     * 开启局域网联机后立刻解除锁步并唤醒等待线程，避免房主客户端状态阻塞联机玩家。
     */
    public void setLanPublished(boolean published, long nowNanos) {
        synchronized (lock) {
            if (this.lanPublished == published) {
                return;
            }
            this.lanPublished = published;
            if (published) {
                this.locked = false;
                this.stableSinceNanos = -1L;
                this.prevServerTickStartNanos = -1L;
                this.microWaitedForServerSeq = -1L;
            } else {
                this.prevServerTickStartNanos = -1L;
                this.consumedServerTickSeq = this.serverTickSeq;
                this.stableSinceNanos = nowNanos;
            }
            lock.notifyAll();
        }
    }

    /**
     * 客户端暂停状态变化时调用，避免暂停菜单期间互相等待。
     */
    public void setPaused(boolean isPaused, long nowNanos) {
        synchronized (lock) {
            if (this.paused == isPaused) {
                return;
            }
            this.paused = isPaused;
            if (isPaused) {
                prevServerTickStartNanos = -1L;
                lastServerTickEndNanos = -1L;
                microWaitedForServerSeq = -1L;
            } else {
                // 取消暂停后重置间隔与出刻基准，避免把暂停时长误判为服务端卡顿
                prevServerTickStartNanos = -1L;
                lastServerTickEndNanos = nowNanos;
                consumedServerTickSeq = serverTickSeq;
                microWaitedForServerSeq = -1L;
                if (!locked) {
                    stableSinceNanos = nowNanos;
                }
            }
            lock.notifyAll();
        }
    }

    /**
     * 在内置服务端即将执行新一刻前调用。
     * 锁步生效且允许阻塞时，等待客户端消费完上一服务端刻，并将实际等待耗时从本刻起始基准中剥离，
     * 防止把等待客户端的时间误判为服务端卡顿。
     */
    public void beforeServerTick(long nowNanos, long currentTargetTickNanos, boolean isFrozen, boolean allowWait) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        synchronized (lock) {
            updateTickRateLocked(currentTargetTickNanos, isFrozen);
            if (!singleplayerSessionActive || lanPublished || !cfg.tickLockstep || paused || isFrozen) {
                lastServerTickStartNanos = nowNanos;
                return;
            }

            long waitedNanos = 0L;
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
                    if (!waitNanos(remaining)) {
                        break;
                    }
                }
                waitedNanos = Math.max(0L, System.nanoTime() - waitStart);
            }

            prevServerTickStartNanos = lastServerTickStartNanos;
            lastServerTickStartNanos = nowNanos + waitedNanos;
        }
    }

    /**
     * 在内置服务端完成当前逻辑刻后调用。
     * 统计本刻耗时与连续稳定时长，决定维持锁步、脱锁或重新上锁，并立即通知客户端。
     */
    public void afterServerTick(long nowNanos, long currentTargetTickNanos, boolean isFrozen) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        synchronized (lock) {
            updateTickRateLocked(currentTargetTickNanos, isFrozen);
            if (!singleplayerSessionActive) {
                return;
            }

            long start = lastServerTickStartNanos >= 0L ? lastServerTickStartNanos : nowNanos;
            long duration = Math.max(0L, nowNanos - start);
            lastServerTickDurationNanos = duration;
            lastServerTickEndNanos = nowNanos;

            long interval = prevServerTickStartNanos >= 0L ? Math.max(0L, start - prevServerTickStartNanos) : targetTickNanos;

            boolean durationLag = duration > (long) (targetTickNanos * LAG_DURATION_RATIO);
            boolean intervalLag = prevServerTickStartNanos >= 0L
                    && interval > (long) (targetTickNanos * LAG_INTERVAL_RATIO)
                    && duration > targetTickNanos / 2L;

            if (!cfg.tickLockstep || lanPublished || paused || isFrozen) {
                locked = false;
                stableSinceNanos = -1L;
            } else if (cfg.unlockOnServerLag && (durationLag || intervalLag)) {
                // 服务端掉出目标 TPS，立刻解除锁步以保障客户端 FPS 与相机跟手度
                locked = false;
                stableSinceNanos = -1L;
            } else {
                // 服务端未卡顿：累计连续稳定时长，满设定秒数（默认 3 秒）后进入锁步
                if (!locked) {
                    if (stableSinceNanos < 0L) {
                        stableSinceNanos = nowNanos;
                    }
                    long requiredStableNanos = (long) (cfg.lockstepRecoverySeconds * 1_000_000_000.0);
                    if (nowNanos - stableSinceNanos >= requiredStableNanos) {
                        locked = true;
                        consumedServerTickSeq = serverTickSeq;
                        microWaitedForServerSeq = -1L;
                    }
                }
            }

            serverTickSeq++;
            lock.notifyAll();
        }
    }

    /**
     * 客户端在每帧尝试执行逻辑刻之前调用。
     * 若锁步激活且客户端跑在服务端前面，则短暂等待服务端出刻。超时卡顿时自动脱锁并放行客户端。
     */
    public ClientTickDecision beforeClientTick(boolean isPaused, boolean isFrozen, boolean allowWait) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        synchronized (lock) {
            if (!singleplayerSessionActive || lanPublished || !cfg.tickLockstep || isPaused || isFrozen) {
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
                if (!waitNanos(remaining)) {
                    break;
                }
            }

            if (serverTickSeq > consumedServerTickSeq) {
                return ClientTickDecision.PROCEED_LOCKSTEP;
            }

            // 客户端已经等满时间窗但服务端仍未产出新一刻：在允许脱锁模式下立刻脱锁并放行渲染
            if (cfg.unlockOnServerLag) {
                locked = false;
                stableSinceNanos = -1L;
                lock.notifyAll();
                return ClientTickDecision.PROCEED_FREE;
            }
            return ClientTickDecision.SKIP_AHEAD;
        }
    }

    /**
     * 客户端完成一次逻辑刻后调用，单步递进已消费服务端刻序号并立即通知服务端推进下一刻。
     */
    public void afterClientTick() {
        synchronized (lock) {
            if (!singleplayerSessionActive) {
                return;
            }
            if (consumedServerTickSeq < serverTickSeq) {
                consumedServerTickSeq++;
                lock.notifyAll();
            }
        }
    }

    /**
     * 计算锁步模式下当前帧应当执行的客户端刻次数以及客户端局部刻计时器相位同步策略。
     *
     * <p>核心相位对齐机制：
     * <ul>
     *   <li>当服务端产出新一刻时，立刻安排 1 次客户端刻并指令客户端计时器将余刻归零对齐，
     *       消除客户端独立计时器与服务端排期相位错位引起的局部刻跳变和周期性假脱锁。</li>
     *   <li>当客户端计时器提前满刻但服务端距上次出刻尚在健康刻长内时，不强制阻塞 12 毫秒也不误判脱锁，
     *       仅在服务端理论出刻前夕做一次至多 3 毫秒的极短微等待；若仍未出刻则跳过本帧冗余刻并把局部刻钳制在刻尾（0.9999）继续流畅渲染。</li>
     *   <li>仅当服务端距上次出刻真实超过动态卡顿阈值（默认目标刻长 1.45 倍）时，才在允许脱锁模式下立刻脱锁放行。</li>
     * </ul>
     */
    public ClientTickSchedule coordinateClientTick(int vanillaTicks, boolean isPaused, boolean isFrozen, long nowNanos) {
        return coordinateClientTick(vanillaTicks, isPaused, isFrozen, nowNanos, true);
    }

    /**
     * 支持显式控制是否允许极短微等待的锁步调度入口（便于确定性单元测试覆盖边界场景）。
     */
    public ClientTickSchedule coordinateClientTick(int vanillaTicks, boolean isPaused, boolean isFrozen,
                                                   long nowNanos, boolean allowWait) {
        SoloSyncConfig cfg = SoloSyncConfig.get();
        synchronized (lock) {
            if (!singleplayerSessionActive || lanPublished || !cfg.tickLockstep || !locked || isPaused || isFrozen) {
                return ClientTickSchedule.keep(vanillaTicks);
            }

            long pendingServerTicks = serverTickSeq - consumedServerTickSeq;
            if (pendingServerTicks > 0L) {
                if (pendingServerTicks > MAX_PENDING_BACKLOG) {
                    consumedServerTickSeq = serverTickSeq - 1L;
                }
                return ClientTickSchedule.resetToZero();
            }

            if (vanillaTicks <= 0) {
                return ClientTickSchedule.keep(0);
            }

            long stallThresholdNanos = (long) (targetTickNanos * LAG_INTERVAL_RATIO);
            long sinceLastServerEnd = lastServerTickEndNanos >= 0L
                    ? Math.max(0L, nowNanos - lastServerTickEndNanos)
                    : 0L;

            if (cfg.unlockOnServerLag && sinceLastServerEnd > stallThresholdNanos) {
                locked = false;
                stableSinceNanos = -1L;
                microWaitedForServerSeq = -1L;
                lock.notifyAll();
                return ClientTickSchedule.keep(vanillaTicks);
            }

            long waitedNanos = 0L;
            boolean tickImminent = lastServerTickEndNanos < 0L
                    || sinceLastServerEnd >= Math.max(0L, targetTickNanos - IMMINENT_TICK_LEAD_NANOS);
            boolean canMicroWait = allowWait
                    && (!cfg.unlockOnServerLag || (tickImminent && microWaitedForServerSeq != serverTickSeq));
            if (canMicroWait) {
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
                    if (!waitNanos(remaining)) {
                        break;
                    }
                }
                waitedNanos = Math.max(0L, System.nanoTime() - waitStart);
            }

            if (!singleplayerSessionActive || lanPublished || !SoloSyncConfig.get().tickLockstep || !locked || paused || frozen) {
                return ClientTickSchedule.keep(vanillaTicks);
            }

            if (serverTickSeq > consumedServerTickSeq) {
                return ClientTickSchedule.resetToZero();
            }

            long effectiveSinceLastEnd = sinceLastServerEnd + waitedNanos;
            if (cfg.unlockOnServerLag && effectiveSinceLastEnd > stallThresholdNanos) {
                locked = false;
                stableSinceNanos = -1L;
                microWaitedForServerSeq = -1L;
                lock.notifyAll();
                return ClientTickSchedule.keep(vanillaTicks);
            }
            return ClientTickSchedule.holdAtEnd();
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
        synchronized (lock) {
            return lastServerTickDurationNanos;
        }
    }

    /** 当前已累计的服务端刻序号 */
    public long getServerTickSeq() {
        synchronized (lock) {
            return serverTickSeq;
        }
    }

    /** 当前已被客户端消费的服务端刻序号 */
    public long getConsumedServerTickSeq() {
        synchronized (lock) {
            return consumedServerTickSeq;
        }
    }

    private void updateTickRateLocked(long currentTargetTickNanos, boolean isFrozen) {
        if (currentTargetTickNanos > 0L) {
            this.targetTickNanos = currentTargetTickNanos;
        }
        if (this.frozen != isFrozen) {
            this.frozen = isFrozen;
            if (isFrozen) {
                this.locked = false;
                this.stableSinceNanos = -1L;
            }
            lock.notifyAll();
        }
    }

    /**
     * 执行带纳秒精度的有限等待，被中断时恢复中断标志并返回 false 以立即退出外层循环。
     */
    private boolean waitNanos(long nanos) {
        if (nanos <= 0L) {
            return true;
        }
        long millis = nanos / 1_000_000L;
        int extraNanos = (int) (nanos % 1_000_000L);
        try {
            lock.wait(millis, extraNanos);
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
