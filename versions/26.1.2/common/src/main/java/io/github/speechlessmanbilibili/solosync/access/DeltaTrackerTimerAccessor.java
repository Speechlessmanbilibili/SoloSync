package io.github.speechlessmanbilibili.solosync.access;

/**
 * 26.1.2 DeltaTracker.Timer 局部刻重算扩展接口。
 */
public interface DeltaTrackerTimerAccessor {

    void solosync$recomputeAfterClientTicks(long nowMillis);
}
