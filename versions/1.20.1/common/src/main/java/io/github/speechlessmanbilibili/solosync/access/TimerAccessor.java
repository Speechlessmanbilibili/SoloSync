package io.github.speechlessmanbilibili.solosync.access;

/**
 * 注入至 1.20.1 Timer 的内部扩展接口，用于在客户端逻辑刻结束后重算局部刻与锁步相位对齐。
 */
public interface TimerAccessor {

    /**
     * 依据当前最新毫秒时间戳重算当帧局部刻并推进时间基准，确保长期时钟不漂移。
     *
     * @param nowMillis 当前毫秒时间戳（Util.getMillis()）
     */
    void solosync$recomputeAfterClientTicks(long nowMillis);

    /**
     * 锁步消费新服务端刻时，将余刻归零并把计时基准对齐至当前毫秒时刻。
     */
    void solosync$resetPhaseToZero(long nowMillis);

    /**
     * 锁步跳过早到的冗余客户端刻时，将局部刻钳制在刻尾防止画面倒退跳变。
     */
    void solosync$holdPhaseAtEnd(long nowMillis);
}
