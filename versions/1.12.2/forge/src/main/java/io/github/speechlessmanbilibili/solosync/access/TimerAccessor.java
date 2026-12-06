package io.github.speechlessmanbilibili.solosync.access;

/**
 * 1.12.2 客户端 Timer 局部刻重算访问接口。
 */
public interface TimerAccessor {

    void solosync$recomputeAfterClientTicks(long nowMillis);
}
