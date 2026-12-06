package io.github.speechlessmanbilibili.solosync.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * SoloSync 客户端与通用配置模型及本地 JSON 持久化管理器。
 * 仅依赖 Minecraft 内置自带的 Gson 库，不引入额外配置前置模组。
 */
public final class SoloSyncConfig {

    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private static volatile SoloSyncConfig instance = new SoloSyncConfig();
    private static volatile Path configPath;

    /** 单人模式下是否启用客户端与内置服务端交替锁步 */
    public boolean tickLockstep = true;

    /** 服务端刻速低于当前目标 TPS 时是否允许客户端自动脱锁，避免掉帧与视角卡顿 */
    public boolean unlockOnServerLag = true;

    /** 服务端卡顿恢复后需要持续稳定多少秒才重新进入锁步模式 */
    public double lockstepRecoverySeconds = SoloSyncConstants.DEFAULT_LOCKSTEP_RECOVERY_SECONDS;

    /** 单人模式下是否强制每刻推送全部实体位置 */
    public boolean syncEntityPositionsEveryTick = true;

    /** 单人模式下是否启用零刻同步模式，使客户端实体位置与服务端当前刻对齐 */
    public boolean zeroTickEntitySync = true;

    /** 是否取消矿车与船等载具额外的 2 刻强行插值延迟 */
    public boolean vehicleZeroExtraLerp = true;

    /** 是否修复实体与 AI 弹射物生成时的相位偏移与首刻回弹 */
    public boolean fixEntitySpawnPhase = true;

    /** 是否等待对应区块网格上传后再隐藏着陆后的下落方块实体（第三方区块渲染器下自动切换为短时安全留影兜底） */
    public boolean smoothFallingBlockLanding = true;

    /** 下落方块挂起渲染的安全兜底最大等待毫秒数 */
    public long fallingBlockMaxHoldMs = SoloSyncConstants.DEFAULT_FALLING_BLOCK_MAX_HOLD_MS;

    /** 是否启用生物身体每刻平滑缓动跟随头部（取消 15 度跳变阈值） */
    public boolean smoothMobBodyRotation = true;

    /** 生物身体每刻追随头部的缓动系数，取值范围 0.05～1.0 */
    public float mobBodyEaseFactor = 0.25f;

    /** 是否让静止且无主动注视目标的生物头部偏航温和贴合身体朝向 */
    public boolean mobYawFollowsBody = false;

    /** 生物头部偏航跟随身体的温和收敛系数，取值范围 0.02～0.5 */
    public float mobYawFollowBodyFactor = 0.12f;

    /** 是否启用生物头部接近目标视角时的平滑减速缓停 */
    public boolean smoothMobHeadRotation = true;

    /** 生物头部进入平滑减速区的角度阈值（单位为度） */
    public float mobHeadSlowZoneDegrees = 20.0f;

    /** 是否在执行完客户端逻辑刻的渲染帧中重算局部刻 */
    public boolean recomputePartialTickAfterClientTick = true;

    /** 是否恢复并优化恶魂发射火球前的蓄力膨胀动画（MC-165038） */
    public boolean ghastChargeSwellAnimation = true;

    /** 恶魂蓄力膨胀动画样式，可选 classic_enhanced 或 pulsing */
    public String ghastSwellStyle = SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED;

    /** 是否修正恶魂火球从嘴部前方位置生成 */
    public boolean ghastFireballMouthSpawn = true;

    /** 是否修复凋灵追击远距目标时左右频繁抖动偏航（MC-272049） */
    public boolean fixWitherFarTargetYawJitter = true;

    /** 是否修复凋灵模型偏心、尾部对齐以及副头瞄准与旋转插值问题 */
    public boolean fixWitherModelAndHeads = true;

    /** 是否修复史莱姆挤压动画未按局部刻插值的问题 */
    public boolean interpolateSlimeSquish = true;

    /** 调试选项：在单人模式开启原版碰撞箱显示时额外绘制服务端实体真实碰撞箱 */
    public boolean renderServerHitboxes = false;

    /** 是否修复近战击退冲量与位移同步跨刻错拍导致的 1～4 刻滞后（MC-297196，全版本生效） */
    public boolean fixKnockbackSyncDelay = true;

    /** 是否修复骑乘载具与坐骑时的水平视角滞后、划船转向抖动与第三人称头部锁死（MC-259512，适用于 1.12.2 至 26.1.2） */
    public boolean fixRidingCameraLagAndBoatJitter = true;

    /** 是否热修 26.3 新分段步进插值器导致的实体移动停顿抽搐（MC-311974，26.3 专属） */
    public boolean fix263StepInterpolationStutter = true;

    /** 是否修复背包、创造栏与坐骑界面中 3D 实体预览锁定 20 FPS 的顿挫问题（MC-265935，全版本生效） */
    public boolean smoothInventoryEntityPreview = true;

    /** 是否修复轻点潜行、疾跑等输入键后因服务端滞后回写导致的视角与 FOV 二次弹跳（MC-248973，全版本生效） */
    public boolean fixRapidInputPoseDoubleBounce = true;

    /** 轻点潜行与疾跑后屏蔽服务端滞后回写的保护时间窗（毫秒，范围 50～600，高延迟多人服可适当调大） */
    public long localInputGuardWindowMs = SoloSyncConstants.DEFAULT_LOCAL_INPUT_GUARD_WINDOW_MS;

    /** 是否修复高速移动射箭与攻击移动生物时的客户端弹射物误撞反弹与瞬移纠偏（MC-280250 与 MC-302221，适用于 1.12.2 至 26.1.2） */
    public boolean fixMovingProjectileClientDeflection = true;

    /** 是否修复 1.21.1 附魔台 3D 书等界面动画误传 realtimeDeltaTicks 导致的顿挫（MC-273464，1.21.1 专属） */
    public boolean fixScreenRenderPartialTick = true;

    /** 是否为疣猪兽攻击挑头动画（1.16.5 及以上）与潜影贝转头补齐局部刻平滑插值（MC-177259 与 MC-201952） */
    public boolean smoothHoglinAndShulkerAnimations = true;

    /** 是否修复 1.21.1 经验球同步位置抽搐与突然跳回问题（MC-278249，1.21.1 专属） */
    public boolean fixExperienceOrbJitter = true;

    /** 是否平滑修复 1.12.2 至 1.21.1 鱿鱼及发光鱿鱼的水中移动顿挫（MC-225422） */
    public boolean smoothSquidMovement = true;

    /**
     * 获取当前生效的全局配置实例。
     */
    public static SoloSyncConfig get() {
        return instance;
    }

    /**
     * 供单元测试或外部热切换直接注入内存配置对象。
     */
    public static void setForTesting(SoloSyncConfig customConfig) {
        applyRuntimeValues(customConfig);
    }

    /**
     * 原子应用一份新的内存配置快照（用于 NeoForge 与 Forge 的 TOML 配置加载、重载及游戏内配置界面同步）。
     */
    public static void applyRuntimeValues(SoloSyncConfig snapshot) {
        SoloSyncConfig target = snapshot == null ? new SoloSyncConfig() : snapshot;
        target.sanitize();
        instance = target;
    }

    /**
     * 将当前全局配置恢复为默认值并写回磁盘（若已绑定 JSON 配置文件）。
     */
    public static synchronized SoloSyncConfig resetToDefaults() {
        SoloSyncConfig fresh = new SoloSyncConfig();
        fresh.sanitize();
        instance = fresh;
        save();
        return fresh;
    }

    /**
     * 从指定配置目录加载配置文件。若不存在则创建默认配置，若内容损坏则先备份坏文件为 .broken 再回退默认值。
     */
    public static synchronized SoloSyncConfig load(Path configDir) {
        Path file = configDir.resolve(SoloSyncConstants.CONFIG_FILE_NAME);
        configPath = file;
        SoloSyncConfig loaded = null;
        if (Files.isRegularFile(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                loaded = GSON.fromJson(reader, SoloSyncConfig.class);
            } catch (Exception ex) {
                // 配置文件损坏时保留坏文件副本并记录错误，避免静默丢失用户改动或阻塞启动
                backupBrokenConfig(file);
                System.err.println("[SoloSync] Failed to parse config " + file + ", backed up and reset to defaults: " + ex.getMessage());
                loaded = null;
            }
        }
        if (loaded == null) {
            loaded = new SoloSyncConfig();
        }
        loaded.sanitize();
        instance = loaded;
        save();
        return loaded;
    }

    /**
     * 将当前配置以原子替换方式写回磁盘，防止并发或断电截断，并在退出前确保清理临时文件。
     */
    public static synchronized void save() {
        Path file = configPath;
        if (file == null) {
            return;
        }
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(instance, writer);
            }
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicFailure) {
                // 部分文件系统不支持原子移动，回退到常规替换移动
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            System.err.println("[SoloSync] Failed to save config " + file + ": " + ex.getMessage());
        } finally {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
            }
        }
    }

    /**
     * 复制当前配置对象的完整字段快照，供游戏内配置界面作为草稿编辑，取消时不污染运行期单例。
     */
    public SoloSyncConfig copy() {
        SoloSyncConfig clone = new SoloSyncConfig();
        clone.tickLockstep = this.tickLockstep;
        clone.unlockOnServerLag = this.unlockOnServerLag;
        clone.lockstepRecoverySeconds = this.lockstepRecoverySeconds;
        clone.syncEntityPositionsEveryTick = this.syncEntityPositionsEveryTick;
        clone.zeroTickEntitySync = this.zeroTickEntitySync;
        clone.vehicleZeroExtraLerp = this.vehicleZeroExtraLerp;
        clone.fixEntitySpawnPhase = this.fixEntitySpawnPhase;
        clone.smoothFallingBlockLanding = this.smoothFallingBlockLanding;
        clone.fallingBlockMaxHoldMs = this.fallingBlockMaxHoldMs;
        clone.smoothMobBodyRotation = this.smoothMobBodyRotation;
        clone.mobBodyEaseFactor = this.mobBodyEaseFactor;
        clone.mobYawFollowsBody = this.mobYawFollowsBody;
        clone.mobYawFollowBodyFactor = this.mobYawFollowBodyFactor;
        clone.smoothMobHeadRotation = this.smoothMobHeadRotation;
        clone.mobHeadSlowZoneDegrees = this.mobHeadSlowZoneDegrees;
        clone.recomputePartialTickAfterClientTick = this.recomputePartialTickAfterClientTick;
        clone.ghastChargeSwellAnimation = this.ghastChargeSwellAnimation;
        clone.ghastSwellStyle = this.ghastSwellStyle;
        clone.ghastFireballMouthSpawn = this.ghastFireballMouthSpawn;
        clone.fixWitherFarTargetYawJitter = this.fixWitherFarTargetYawJitter;
        clone.fixWitherModelAndHeads = this.fixWitherModelAndHeads;
        clone.interpolateSlimeSquish = this.interpolateSlimeSquish;
        clone.renderServerHitboxes = this.renderServerHitboxes;
        clone.fixKnockbackSyncDelay = this.fixKnockbackSyncDelay;
        clone.fixRidingCameraLagAndBoatJitter = this.fixRidingCameraLagAndBoatJitter;
        clone.fix263StepInterpolationStutter = this.fix263StepInterpolationStutter;
        clone.smoothInventoryEntityPreview = this.smoothInventoryEntityPreview;
        clone.fixRapidInputPoseDoubleBounce = this.fixRapidInputPoseDoubleBounce;
        clone.localInputGuardWindowMs = this.localInputGuardWindowMs;
        clone.fixMovingProjectileClientDeflection = this.fixMovingProjectileClientDeflection;
        clone.fixScreenRenderPartialTick = this.fixScreenRenderPartialTick;
        clone.smoothHoglinAndShulkerAnimations = this.smoothHoglinAndShulkerAnimations;
        clone.fixExperienceOrbJitter = this.fixExperienceOrbJitter;
        clone.smoothSquidMovement = this.smoothSquidMovement;
        return clone;
    }

    /**
     * 校验并规范所有数值区间与枚举字符串，防止手工改坏配置引发异常。
     */
    public void sanitize() {
        if (Double.isNaN(lockstepRecoverySeconds) || Double.isInfinite(lockstepRecoverySeconds)) {
            lockstepRecoverySeconds = SoloSyncConstants.DEFAULT_LOCKSTEP_RECOVERY_SECONDS;
        }
        lockstepRecoverySeconds = Math.max(0.5, Math.min(30.0, lockstepRecoverySeconds));

        if (fallingBlockMaxHoldMs < 50L || fallingBlockMaxHoldMs > 2000L) {
            fallingBlockMaxHoldMs = fallingBlockMaxHoldMs <= 0L
                    ? SoloSyncConstants.DEFAULT_FALLING_BLOCK_MAX_HOLD_MS
                    : Math.max(50L, Math.min(2000L, fallingBlockMaxHoldMs));
        }

        if (localInputGuardWindowMs < SoloSyncConstants.MIN_LOCAL_INPUT_GUARD_WINDOW_MS
                || localInputGuardWindowMs > SoloSyncConstants.MAX_LOCAL_INPUT_GUARD_WINDOW_MS) {
            localInputGuardWindowMs = localInputGuardWindowMs <= 0L
                    ? SoloSyncConstants.DEFAULT_LOCAL_INPUT_GUARD_WINDOW_MS
                    : Math.max(SoloSyncConstants.MIN_LOCAL_INPUT_GUARD_WINDOW_MS,
                            Math.min(SoloSyncConstants.MAX_LOCAL_INPUT_GUARD_WINDOW_MS, localInputGuardWindowMs));
        }

        if (Float.isNaN(mobBodyEaseFactor) || Float.isInfinite(mobBodyEaseFactor)) {
            mobBodyEaseFactor = 0.25f;
        }
        mobBodyEaseFactor = Math.max(0.05f, Math.min(1.0f, mobBodyEaseFactor));

        if (Float.isNaN(mobYawFollowBodyFactor) || Float.isInfinite(mobYawFollowBodyFactor)) {
            mobYawFollowBodyFactor = 0.12f;
        }
        mobYawFollowBodyFactor = Math.max(0.02f, Math.min(0.5f, mobYawFollowBodyFactor));

        if (Float.isNaN(mobHeadSlowZoneDegrees) || Float.isInfinite(mobHeadSlowZoneDegrees)) {
            mobHeadSlowZoneDegrees = 20.0f;
        }
        mobHeadSlowZoneDegrees = Math.max(5.0f, Math.min(90.0f, mobHeadSlowZoneDegrees));

        if (!SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED.equals(ghastSwellStyle)
                && !SoloSyncConstants.GHAST_STYLE_PULSING.equals(ghastSwellStyle)) {
            ghastSwellStyle = SoloSyncConstants.GHAST_STYLE_CLASSIC_ENHANCED;
        }
    }

    private static void backupBrokenConfig(Path original) {
        try {
            Path backup = original.resolveSibling(original.getFileName() + ".broken");
            Files.copy(original, backup, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
        }
    }
}
