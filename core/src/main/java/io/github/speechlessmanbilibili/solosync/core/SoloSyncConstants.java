package io.github.speechlessmanbilibili.solosync.core;

/**
 * SoloSync 全局标识与基础常量定义。
 * 所有跨版本与跨加载器共享的固定常量均集中在此处维护。
 */
public final class SoloSyncConstants {

    /** 模组唯一标识符 */
    public static final String MOD_ID = "solosync";

    /** 模组对外显示名称 */
    public static final String MOD_NAME = "SoloSync";

    /** 模组当前语义化版本号 */
    public static final String MOD_VERSION = "1.0.1";

    /** 默认配置文件名 */
    public static final String CONFIG_FILE_NAME = "solosync.json";

    /** 标准 20 TPS 对应的单刻毫秒数 */
    public static final float DEFAULT_MS_PER_TICK = 50.0f;

    /** 标准 20 TPS 对应的单刻纳秒数 */
    public static final long DEFAULT_NANOS_PER_TICK = 50_000_000L;

    /** 服务端卡顿恢复锁步所需的默认连续稳定秒数 */
    public static final double DEFAULT_LOCKSTEP_RECOVERY_SECONDS = 3.0;

    /** 下落方块等待区块网格刷新的默认安全兜底毫秒数，防止极端情况下实体残留 */
    public static final long DEFAULT_FALLING_BLOCK_MAX_HOLD_MS = 250L;

    /** 轻点潜行与疾跑防滞后回写保护时间窗默认值（毫秒） */
    public static final long DEFAULT_LOCAL_INPUT_GUARD_WINDOW_MS = 150L;

    /** 轻点潜行与疾跑防滞后回写保护时间窗下限（毫秒） */
    public static final long MIN_LOCAL_INPUT_GUARD_WINDOW_MS = 50L;

    /** 轻点潜行与疾跑防滞后回写保护时间窗上限（毫秒），兼顾高延迟多人服务器 */
    public static final long MAX_LOCAL_INPUT_GUARD_WINDOW_MS = 600L;

    /** 单人实体同步 LOD 近处全频（1 刻）默认距离半径（格） */
    public static final long DEFAULT_ENTITY_SYNC_LOD_NEAR_BLOCKS = 48L;

    /** 单人实体同步 LOD 近处全频距离半径下限（格） */
    public static final long MIN_ENTITY_SYNC_LOD_NEAR_BLOCKS = 16L;

    /** 单人实体同步 LOD 近处全频距离半径上限（格） */
    public static final long MAX_ENTITY_SYNC_LOD_NEAR_BLOCKS = 128L;

    /** 单人实体同步 LOD 中处半频（2 刻）默认距离半径（格） */
    public static final long DEFAULT_ENTITY_SYNC_LOD_MID_BLOCKS = 80L;

    /** 单人实体同步 LOD 中处半频距离半径下限（格） */
    public static final long MIN_ENTITY_SYNC_LOD_MID_BLOCKS = 24L;

    /** 单人实体同步 LOD 中处半频距离半径上限（格） */
    public static final long MAX_ENTITY_SYNC_LOD_MID_BLOCKS = 192L;

    /** 恶魂蓄力膨胀动画经典增强样式标识 */
    public static final String GHAST_STYLE_CLASSIC_ENHANCED = "classic_enhanced";

    /** 恶魂蓄力膨胀动画呼吸脉动样式标识 */
    public static final String GHAST_STYLE_PULSING = "pulsing";

    private SoloSyncConstants() {
    }
}
