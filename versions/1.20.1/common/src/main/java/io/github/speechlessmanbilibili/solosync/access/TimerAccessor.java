package io.github.speechlessmanbilibili.solosync.access;

/**
 * 注入至 1.20.1 Timer 的内部扩展接口，用于在客户端逻辑刻结束后重算局部刻。
 */
public interface TimerAccessor {

    /**
     * 依据当前最新毫秒时间戳重算当帧局部刻并推进时间基准，确保长期时钟不漂移。
     *
     * @param nowMillis 当前毫秒时间戳（Util.getMillis()）
     */
    void solosync$recomputeAfterClientTicks(long nowMillis);
}
