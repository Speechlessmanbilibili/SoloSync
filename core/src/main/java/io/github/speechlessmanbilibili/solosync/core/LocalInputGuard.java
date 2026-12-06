package io.github.speechlessmanbilibili.solosync.core;

/**
 * 本地玩家轻点潜行与疾跑防滞后回写保护窗口状态机（MC-248973 与 MC-159163）。
 *
 * <p>仅在客户端主动切换潜行或疾跑键后的极短时间窗内（默认 150 毫秒）屏蔽服务端滞后回传的旧输入位，
 * 既能彻底根治轻点按键导致的镜头与 FOV 二次弹跳，又不会吞掉服务端权威断疾跑或活塞压顶强制姿态变更。
 */
public final class LocalInputGuard {

    /** 主动切换输入键后屏蔽服务端滞后回写的保护时间窗（毫秒） */
    public static final long INPUT_GRACE_WINDOW_MS = 150L;

    private static final LocalInputGuard GLOBAL = new LocalInputGuard();

    private volatile boolean initialized = false;
    private volatile boolean lastShiftDown = false;
    private volatile boolean lastSprinting = false;
    private volatile long lastShiftToggleMillis = 0L;
    private volatile long lastSprintToggleMillis = 0L;

    public static LocalInputGuard getInstance() {
        return GLOBAL;
    }

    /**
     * 切换或退出世界时重置输入保护状态。
     */
    public void reset() {
        initialized = false;
        lastShiftDown = false;
        lastSprinting = false;
        lastShiftToggleMillis = 0L;
        lastSprintToggleMillis = 0L;
    }

    /**
     * 每刻由本地玩家上报当前主动输入状态，检测到潜行或疾跑状态翻转时刷新对应保护时间窗。
     */
    public void recordLocalInput(boolean shiftDown, boolean sprinting, long nowMillis) {
        if (!initialized) {
            initialized = true;
            lastShiftDown = shiftDown;
            lastSprinting = sprinting;
            return;
        }
        if (shiftDown != lastShiftDown) {
            lastShiftDown = shiftDown;
            lastShiftToggleMillis = nowMillis;
        }
        if (sprinting != lastSprinting) {
            lastSprinting = sprinting;
            lastSprintToggleMillis = nowMillis;
        }
    }

    /** 当前是否处于本地主动切换潜行键后的短暂防回写窗口内 */
    public boolean isShiftProtected(long nowMillis) {
        return initialized && lastShiftToggleMillis > 0L && (nowMillis - lastShiftToggleMillis) <= INPUT_GRACE_WINDOW_MS;
    }

    /** 当前是否处于本地主动切换疾跑键后的短暂防回写窗口内 */
    public boolean isSprintProtected(long nowMillis) {
        return initialized && lastSprintToggleMillis > 0L && (nowMillis - lastSprintToggleMillis) <= INPUT_GRACE_WINDOW_MS;
    }

    /**
     * 将服务端共享标志字节中的受保护输入位替换为本地状态，同时完整保留其余服务端权威位。
     * 共享标志位定义：位 1（0x02）为潜行，位 3（0x08）为疾跑。
     */
    public byte maskServerSharedFlags(byte serverFlags, boolean localShift, boolean localSprint, long nowMillis) {
        int masked = serverFlags & 0xFF;
        if (isShiftProtected(nowMillis)) {
            masked = localShift ? (masked | 0x02) : (masked & ~0x02);
        }
        if (isSprintProtected(nowMillis)) {
            masked = localSprint ? (masked | 0x08) : (masked & ~0x08);
        }
        return (byte) masked;
    }
}
