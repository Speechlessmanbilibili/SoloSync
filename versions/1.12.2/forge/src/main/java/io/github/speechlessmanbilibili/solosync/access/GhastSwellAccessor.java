package io.github.speechlessmanbilibili.solosync.access;

/**
 * 1.12.2 恶魂客户端蓄力膨胀动画访问接口。
 */
public interface GhastSwellAccessor {

    void solosync$tickClientChargeSwell();

    float solosync$getPrevChargeProgress();

    float solosync$getChargeProgress();
}
