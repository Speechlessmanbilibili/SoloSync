package io.github.speechlessmanbilibili.solosync.access;

/**
 * 1.12.2 客户端 Timer 局部刻重算与锁步相位对齐访问接口。
 */
public interface TimerAccessor {

    void solosync$recomputeAfterClientTicks(long nowMillis);

    void solosync$resetPhaseToZero(long nowMillis);

    void solosync$holdPhaseAtEnd(long nowMillis);
}
