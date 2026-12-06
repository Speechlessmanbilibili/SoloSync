package io.github.speechlessmanbilibili.solosync.access;

/**
 * 26.1.2 恶魂客户端蓄力膨胀动画状态访问接口。
 */
public interface GhastSwellAccessor {

    void solosync$tickClientChargeSwell();

    float solosync$getPrevChargeProgress();

    float solosync$getChargeProgress();
}
