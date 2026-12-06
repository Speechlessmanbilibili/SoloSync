package io.github.speechlessmanbilibili.solosync.access;

/**
 * 注入至 DeltaTracker.Timer 的内部扩展接口，用于在客户端逻辑刻执行完毕后重算局部刻与锁步相位对齐。
 */
public interface DeltaTrackerTimerAccessor {

    /**
     * 基于最新毫秒时间戳重算当前帧的局部刻并同步推进时间基准，确保长期不漂移。
     *
     * @param nowMillis 当前最新毫秒时间（来自 Util.getMillis()）
     */
    void solosync$recomputeAfterClientTicks(long nowMillis);

    /**
     * 锁步消费新服务端刻时，将局部刻残差归零并把时间基准对齐至当前毫秒时刻。
     */
    void solosync$resetPhaseToZero(long nowMillis);

    /**
     * 锁步跳过早到的冗余客户端刻时，将局部刻残差钳制在刻尾（0.9999）防止画面倒退跳变。
     */
    void solosync$holdPhaseAtEnd(long nowMillis);
}
