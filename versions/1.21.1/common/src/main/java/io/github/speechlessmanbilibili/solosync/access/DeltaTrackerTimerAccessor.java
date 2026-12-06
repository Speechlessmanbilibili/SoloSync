package io.github.speechlessmanbilibili.solosync.access;

/**
 * 注入至 DeltaTracker.Timer 的内部扩展接口，用于在客户端逻辑刻执行完毕后重算局部刻。
 */
public interface DeltaTrackerTimerAccessor {

    /**
     * 基于最新毫秒时间戳重算当前帧的局部刻并同步推进时间基准，确保长期不漂移。
     *
     * @param nowMillis 当前最新毫秒时间（来自 Util.getMillis()）
     */
    void solosync$recomputeAfterClientTicks(long nowMillis);
}
