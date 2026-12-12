<div align="center">

<img src="docs/icon.png" alt="SoloSync" width="128" height="128" />

# SoloSync

**消除 Minecraft 单人模式刻失步、实体延迟与动画断层的轻量化同步修复模组。**

[![CI](https://img.shields.io/github/actions/workflow/status/Speechlessmanbilibili/SoloSync/ci.yml?branch=main&style=flat-square&label=CI)](https://github.com/Speechlessmanbilibili/SoloSync/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/Speechlessmanbilibili/SoloSync?style=flat-square&color=3fb950)](https://github.com/Speechlessmanbilibili/SoloSync/releases)
[![License](https://img.shields.io/github/license/Speechlessmanbilibili/SoloSync?style=flat-square&color=2f81f7)](LICENSE)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.12.2%20%7C%201.16.5%20%7C%201.20.1%20%7C%201.21.1%20%7C%2026.1.x%20%7C%2026.3%20%7C%2026.4-orange?style=flat-square)](https://github.com/Speechlessmanbilibili/SoloSync/releases)
[![Loaders](https://img.shields.io/badge/Loaders-Fabric%20%7C%20Forge%20%7C%20NeoForge-blueviolet?style=flat-square)](https://github.com/Speechlessmanbilibili/SoloSync/releases)

[English](README.md) | **简体中文**

</div>

---

**SoloSync** 是一款基于 MIT 协议开源的轻量化 Minecraft 模组，旨在彻底消除单人模式下内置服务端与客户端异步运行导致的抖动、实体延迟与动画断层，并顺带修复一系列影响观感与手感的经典原版视觉及插值问题。

- **轻量零额外依赖**：1.16.5 至 26.4 版本无需任何强制第三方前置依赖，仅凭对应加载器自带环境即可运行；1.12.2 Forge 版本以 [MixinBooter](https://github.com/CleanroomMC/MixinBooter) 作为 Mixin 前置，并天然兼容 Cleanroom 加载器。
- **单人与多人友好**：支持单人客户端独立使用与多人服务器双端部署，仅客户端安装即可加入任意原版或模组服务器。
- **完善本地化与配置界面**：内置简体中文（`zh_cn`）、繁体中文（`zh_tw`）、文言文（`lzh`）与英文（`en_us`）四语界面词条，各加载器均提供开箱即用的游戏内配置页。

## 支持版本与下载

可直接前往 [GitHub Releases](https://github.com/Speechlessmanbilibili/SoloSync/releases) 页面获取各版本预构建产物：

| Minecraft 版本      | 支持加载器           | Java 要求     | 备注                                                                                 |
| ----------------- | --------------- | ----------- | ---------------------------------------------------------------------------------- |
| 1.12.2            | Forge           | Java 8 及以上  | 需安装 `MixinBooter`（兼容 Cleanroom）                                                    |
| 1.16.5            | Fabric、Forge    | Java 8 及以上  | Fabric 版原生兼容 1.16.2～1.16.5 与 Combat Test 8c（`1.16.3-combat.8.c` 与 `1.16_combat-6`） |
| 1.20.1            | Fabric、Forge    | Java 17 及以上 | 无强制第三方依赖                                                                           |
| 1.21.1            | Fabric、NeoForge | Java 21 及以上 | 无强制第三方依赖                                                                           |
| 26.1.2（兼容 26.1.x） | Fabric、NeoForge | Java 25 及以上 | 无强制第三方依赖                                                                           |
| 26.3              | Fabric、NeoForge | Java 25 及以上 | 无强制第三方依赖                                                                           |
| 26.4              | Fabric、NeoForge | Java 25 及以上 | 无强制第三方依赖                                                                           |

## 核心特性

### 单人同步与低延迟架构

- **客户端与内置服务端交替锁步与纳秒级锁相计时器**：在纯单人内置服务端运行稳定时，使服务端与客户端按“服务端 1 刻、客户端 1 刻”严格交替推进，并启用纳秒级锁相连续局部刻（`nanosecondPhaseLockedTimer`），彻底消除 144 Hz、165 Hz 等非 20 整倍刷新率显示器下的周期性速度锯齿与假脱锁；高版本完整适配 `/tick rate`、`/tick freeze` 与 `/tick sprint`，开启局域网联机时自动停用。
- **全零阻塞动态前导离散输入引擎**（`lowLatencyLeadInput`，默认开启）：覆盖全部 7 个版本的高响应零阻塞管线；在单人锁步稳定后，根据内置服务端实时 MSPT 动态计算前导窗口（1.5～22 ms），在逻辑刻边界前的渲染帧尾提前派发攻击、放置、挖掘、开箱、举盾与射箭等离散输入并异步唤醒服务端在独立核心提前算完，全程 0 ms 客户端阻塞且保持 100% 单时钟渲染，在 240 Hz 满载、垂直同步、160 FPS 重光影及不锁帧 400～1000 FPS 场景下均零掉帧、零退档，同时将离散与击退起步延迟压低至约 30 ms 并保持怪物 AI 位姿 2～10 ms 新鲜度。
- **服务端卡顿自动脱锁与稳定恢复**：当内置服务端低于当前目标刻速发生明显卡顿时，客户端立即脱锁保持流畅帧率与自由视角，待服务端连续稳定无卡顿满 3 秒（可配置）后再自动重新进入锁步。
- **刻后延后同步、实体类型分流与超预算动态 LOD、零刻对齐**：1.16.5 至 26.3 在单人模式下将服务端实体位置同步延后至实体逻辑刻完成后再广播（`deferEntitySyncAfterTick`，26.4 原版已原生修复），消除固有 1 刻管线滞后；搭配智能类型分流与超预算动态距离 LOD（`entitySyncLod`）——平时活跃生物不超过密度预算（`entitySyncLodDensityBudget`，默认 100 个）时常规生物全视距每 1 刻满频同步，掉落物与经验球自动按 16 格 2 刻与 32 格 4 刻分流、插地箭矢保持原版 20 刻；仅当刷怪塔或大牧场超出密度预算或服务端 MSPT 超过 60% 时，才自动按面积比例平滑启动距离分层保近处满频，同时保障原版传送纠偏周期不被加速。
- **载具去多余插值与生成相位对齐**：移除矿车与船在原版中额外叠加的强行插值延迟，并修正新生成实体与 AI 发射弹射物在客户端首刻因历史坐标未对齐导致的瞬间回弹。
- **客户端刻后局部刻重算**：在执行过逻辑刻的渲染帧中于刻结束后采用时间守恒算法重算局部刻，并同步推进时间基准避免长期漂移，消除渲染时刻回溯感。
- **两阶段下落方块无缝着陆**：下落方块落地转化为静态方块后暂留补绘，原版渲染下精准等待着陆之后新发起的区块网格重建上传完成再释放，并在区块卸载时及时清理；检测到 Sodium、Embeddium 或 Rubidium 时自动切换为短时安全留影兜底（不超 65 毫秒），消除着陆瞬间闪空。
- **调试碰撞箱与 F3 同步遥测**：可选 `renderServerHitboxes` 在单人开启 `F3 + B` 时以绿色线框显示服务端真实碰撞箱；可选 `showDebugSyncHud` 在 F3 调试屏幕左侧附加单行同步遥测，实时展示锁步与前导状态（`LOCKED(LEAD ...)`、`LOCKED` 或 `UNLOCKED`）、MSPT、相位误差、脱锁计数与当前 LOD 密度状态。

### 生物平滑动画与原版视觉修复

- **生物身体、头部与骷髅侧移平滑转向**（`MC-121706`）：取消原版站立时 15 度跳变阈值，改为每刻缓动追随头部；头部接近注视目标时平滑减速缓停，支持可选的静止偏航贴合身体配置，并修复骷髅等弓手生物侧移射击时绕过视线控制器导致的头部抽搐回正。
- **恶魂蓄力膨胀、嘴部火球与平滑飞行**（`MC-165038` 与 `MC-185626`）：恢复并优化自 1.3 起缺失的恶魂发射前蓄力膨胀动画（提供经典增强 `classic_enhanced` 与呼吸脉动 `pulsing` 两种风格，自动避让友好恶魂变体），修正火球从恶魂嘴部前方生成，并在 1.16.5～26.4 将恶魂与快乐恶魂每隔 2～6 刻的单次脉冲推力均摊为每刻平滑加速度（保持总冲量与均速不变）。
- **山羊冲撞、疣猪兽攻击与潜影贝转头插值**（`MC-177259` 与 `MC-201952`）：补齐山羊冲撞低头（1.20.1～26.4）、疣猪兽挑头攻击（1.16.5 及以上）与潜影贝转头的帧间连续局部刻插值。
- **凋灵偏航防抖与模型对齐**（`MC-272049`）：修复凋灵远距追击时主身左右高频抖动，并修正凋灵模型脊柱与尾部偏心、副头旋转枢轴偏移、左右副头索引反转与副头旋转缺失局部刻插值等问题。
- **史莱姆挤压、近战击退延迟与骑乘视角修复**（`MC-297196`、`MC-259512`、`MC-122731` 与 `MC-258579`）：修复 1.12.2～1.21.1 史莱姆挤压历史字段赋值倒置、消除 1.12.2～26.3 近战击退后 1～4 刻迟滞（26.4 原版已修复），以及 1.12.2～26.1.2 骑乘载具时的水平鼠标 1 刻滞后、划船转向抖动与第三人称头部僵直。
- **26.3 / 26.4 分段步进插值、`/tick step` 与 26.4 同步修复回迁**（`MC-311974`、`MC-311976`、`MC-311292`、`MC-311328`、`MC-302022`、`MC-93533`、`MC-311195`、`MC-311994`、`MC-312035`、`MC-313885`、`MC-311883`、`MC-311727`、`MC-311788` 与 `MC-299060`）：修复 26.3 步进插值器抽搐及 26.3 与 26.4 冻结 `/tick step` 插值回弹；全面回迁经验球熔岩弹跳双端确定性同步（1.12.2～26.3）、盔甲架放置首刻朝向同步（1.12.2～26.3）、26.3 延迟挖掘传参修正、26.3 与 26.4 创造切生存残留 5 刻破坏延迟清理、26.3 怪物扎堆寻路卡住防抖、26.3 高速移动幽灵方块支持块刷新与 26.1.2 / 26.3 物品展示框传送与转向视觉同步。
- **26.x 展示实体插值同步修复**（`MC-295859` 与 `MC-280245`）：在 26.1.2、26.3 与 26.4 保护 `teleport_duration` 不被零刻模式抹平，改用精确刻边界进度替代帧率相关缓存进度，并在连续或中途矩阵变换更新时准确重置插值起始刻。
- **暂停跳帧、旋转包断插值、三角函数溢出与静态实体传送修复**（`MC-142160`、`MC-266656`、`MC-255263`、`MC-199467`、`MC-245895` 与 `MC-44654`）：消除 1.12.2～1.20.1 单人暂停与恢复瞬间的全场景跳帧、防止 1.16.5 与 1.20.1 纯旋转数据包打断位置插值、修复 1.12.2～1.21.1 长期存活实体动画与视角摇晃因整数溢出冻结，并修复 1.12.2～26.1.2 末地水晶与药水云被推动或传送后客户端不刷新位置。
- **刷怪笼旋转、披风出生甩动、1.16.5 鞘翅与游泳俯仰修复**（`MC-111339`、`MC-238971`、`MC-127749`、`MC-194080` 与 `MC-262804`）：修复全版本刷怪笼与试炼刷怪笼内部生物抖动抽搐、全版本玩家出生与重生首刻披风甩动、1.16.5 披风缺失局部刻插值与鞘翅帧率相关抽搐，以及 1.16.5 与 1.20.1 玩家游泳俯仰角抽搐。
- **界面预览、轻点防双跳、移动射箭与旧版专项修复**（`MC-265935`、`MC-270630`、`MC-248973`、`MC-159163`、`MC-280250`、`MC-302221`、`MC-121719`、`MC-105139`、`MC-273464`、`MC-278249` 与 `MC-225422`）：平滑背包与坐骑 3D 预览、保护轻点潜行与疾跑输入（`localInputGuardWindowMs`，默认 `150` 毫秒，支持 `50`～`600` 毫秒）、防止 1.12.2～26.1.2 移动射箭误反弹、修复 1.12.2 附魔台书本动画与实体头部插值、修复 1.21.1 附魔台书本与经验球抽搐，并平滑 1.12.2～1.21.1 鱿鱼游动。

## 多人模式兼容性

本模组仅安装在客户端时即可正常加入任意原版或模组服务器，所有纯客户端渲染与插值改进均会自动生效；若服务端也安装本模组，则可进一步激活服务端侧同步优化：

| 特性 | 仅客户端安装 | 客户端与服务端均安装 |
| --- | --- | --- |
| 单人交替锁步、服务端锁相对齐、零阻塞前导输入、类型与密度 LOD、零刻同步与暂停跳帧修复 | 仅单人本地生效 | 仅单人本地生效 |
| 纳秒级客户端计时器、局部刻重算、两阶段下落方块着陆、F3 遥测与界面 3D 预览插值 | 生效 | 生效 |
| 生物身体平滑、恶魂膨胀、山羊、疣猪兽、潜影贝、史莱姆、凋灵模型、刷怪笼、披风、鞘翅、游泳与三角溢出修复 | 生效 | 生效 |
| 骑乘视角、轻点输入防双跳、箭矢防误反弹、旋转包插值、创造切生存破坏延迟、盔甲架首刻朝向、26.x 展示实体与 26.3 步进修复 | 生效 | 生效 |
| 近战击退防延迟、弹射物首刻同步、生物头部减速、骷髅侧移、恶魂嘴部火球与平滑飞行、静态实体传送、凋灵偏航防抖、经验球熔岩同步、26.3 延迟挖掘与扎堆寻路防抖、幽灵方块与物品展示框同步 | 不生效 | 生效 |

## 配置文件与游戏内配置界面

全端配置界面统一由声明式配置元数据（`SoloSyncConfigSchema`）驱动，均支持独立草稿编辑（取消不污染运行期配置）与一键**恢复默认配置**：

- **NeoForge**（1.21.1、26.1.2、26.3 与 26.4）：使用原生 TOML 配置 `config/solosync.toml`，并在游戏内模组列表中直接集成 NeoForge 原生自带配置界面，修改后即时生效。
- **Forge**（1.12.2）：使用原生 Forge 配置 `config/solosync.cfg`，并在游戏内模组列表中直接集成 Forge 原生 `GuiConfig` 配置界面。
- **Forge**（1.16.5 与 1.20.1）：使用原生 TOML 配置 `config/solosync.toml`，并在模组列表提供“配置”入口（1.20.1 优先软兼容 YACL 或 Cloth Config，1.16.5 优先软兼容 Cloth Config，未安装时自动启用内置轻量原生配置页）。
- **Fabric**（1.16.5、1.20.1、1.21.1、26.1.2、26.3 与 26.4）：使用 JSON 配置 `config/solosync.json`，并提供 Mod Menu 可选软兼容入口（1.20.1 及以上优先软兼容 YACL 或 Cloth Config，1.16.5 优先软兼容 Cloth Config，未安装时自动启用内置轻量原生配置页）。

<details>
<summary>展开查看 <code>config/solosync.json</code> 完整默认字段参考</summary>

```json
{
  "tickLockstep": true,
  "unlockOnServerLag": true,
  "lockstepRecoverySeconds": 3.0,
  "nanosecondPhaseLockedTimer": true,
  "lowLatencyLeadInput": true,
  "syncEntityPositionsEveryTick": true,
  "entitySyncLod": true,
  "entitySyncLodDensityBudget": 100,
  "deferEntitySyncAfterTick": true,
  "zeroTickEntitySync": true,
  "vehicleZeroExtraLerp": true,
  "fixEntitySpawnPhase": true,
  "smoothFallingBlockLanding": true,
  "fallingBlockMaxHoldMs": 250,
  "smoothMobBodyRotation": true,
  "mobBodyEaseFactor": 0.25,
  "mobYawFollowsBody": false,
  "mobYawFollowBodyFactor": 0.12,
  "smoothMobHeadRotation": true,
  "mobHeadSlowZoneDegrees": 20.0,
  "recomputePartialTickAfterClientTick": true,
  "ghastChargeSwellAnimation": true,
  "ghastSwellStyle": "classic_enhanced",
  "ghastFireballMouthSpawn": true,
  "smoothGhastFlightAcceleration": true,
  "smoothGoatRammingAnimation": true,
  "fixWitherFarTargetYawJitter": true,
  "fixWitherModelAndHeads": true,
  "interpolateSlimeSquish": true,
  "renderServerHitboxes": false,
  "showDebugSyncHud": false,
  "fixKnockbackSyncDelay": true,
  "fixRidingCameraLagAndBoatJitter": true,
  "fix263StepInterpolationStutter": true,
  "fix263TickStepInterpolation": true,
  "smoothInventoryEntityPreview": true,
  "fixPausePartialTickJump": true,
  "fixRotationPacketBreaksLerp": true,
  "fixTrigOverflowAnimationFreeze": true,
  "fixStaticEntityTeleportSync": true,
  "fixRapidInputPoseDoubleBounce": true,
  "localInputGuardWindowMs": 150,
  "fixMovingProjectileClientDeflection": true,
  "fixScreenRenderPartialTick": true,
  "smoothHoglinAndShulkerAnimations": true,
  "fixExperienceOrbJitter": true,
  "smoothSquidMovement": true,
  "smoothSpawnerMobSpin": true,
  "fixCapeSpawnAndElytraJitter": true,
  "smoothSwimPitchTransition": true,
  "fix112GuiEnchantmentAndHeadLerp": true,
  "fixSkeletonStrafingLookJitter": true,
  "fixDisplayEntityInterpolationSync": true,
  "fixExperienceOrbLavaDesync": true,
  "fixArmorStandSpawnRotation": true,
  "fix263DelayedBlockBreakSync": true,
  "fixCreativeAttackBreakDelay": true,
  "fixCrowdPathStuckJitter": true,
  "fixGhostBlockAndItemFrameSync": true
}
```

</details>

## 项目结构与本地构建

仓库采用“纯 Java 核心算法库 + 按 Minecraft 版本分治的多加载器工程”架构：

- `core/`：不依赖任何 Minecraft 类的纯 Java 8 核心算法、状态机、配置模型、JUnit 5 单元测试与 `syncLang` / `checkLang` 语言同步校验任务。
- `i18n/`：四语词条单一源头（`en_us`、`zh_cn`、`zh_tw`、`lzh`）及少量版本特化覆盖。
- `versions/1.12.2/`：Minecraft 1.12.2 的 Forge 与 MixinBooter 适配模块（Gradle 8.13，Java 8 工具链）。
- `versions/1.16.5/`：Minecraft 1.16.5 的 `common`、`fabric` 与 `forge` 模块（Gradle 8.13，Java 8 工具链；Fabric 产物同时兼容 1.16.2～1.16.5 与 Combat Test 8c）。
- `versions/1.20.1/`：Minecraft 1.20.1 的 `common`、`fabric` 与 `forge` 模块（Gradle 8.13，Java 17）。
- `versions/1.21.1/`：Minecraft 1.21.1 的 `common`、`fabric` 与 `neoforge` 模块（Gradle 8.13，Java 21）。
- `versions/26.1.2/`：Minecraft 26.1.2 的 `common`、`fabric` 与 `neoforge` 模块（Gradle 9.5.1，Java 25）。
- `versions/26.3/`：Minecraft 26.3 的 `common`、`fabric` 与 `neoforge` 模块（Gradle 9.5.1，Java 25）。
- `versions/26.4/`：Minecraft 26.4 的 `common`、`fabric` 与 `neoforge` 模块（Gradle 9.8.2，Java 25）。

```bash
# 运行核心模块单元测试并校验 28 份四语语言文件无漂移
(cd core && ./gradlew check)

# 从 i18n/ 单一源头重新同步全部四语语言文件
(cd core && ./gradlew syncLang)

# 使用自带 Gradle Wrapper 按需构建各 Minecraft 版本产物
(cd versions/1.12.2 && ./gradlew :forge:build)
(cd versions/1.16.5 && ./gradlew :fabric:build :forge:build)
(cd versions/1.20.1 && ./gradlew :fabric:build :forge:build)
(cd versions/1.21.1 && ./gradlew :fabric:build :neoforge:build)
(cd versions/26.1.2 && ./gradlew :fabric:build :neoforge:build)
(cd versions/26.3 && ./gradlew :fabric:build :neoforge:build)
(cd versions/26.4 && ./gradlew :fabric:build :neoforge:build)
```

## 官方下载与防伪校验

SoloSync 的官方预构建产物**仅**发布于本仓库 [GitHub Releases](https://github.com/Speechlessmanbilibili/SoloSync/releases)，自 `v1.0.1` 起同时提供 `SHA256SUMS.txt` 哈希表与 GitHub 官方签发的构建来源证明，可使用以下命令校验任意 JAR 是否为本仓库官方构建：

```bash
gh attestation verify solosync-<mc>-<ver>-<loader>.jar --repo Speechlessmanbilibili/SoloSync
```

更多校验方式与假冒分发反馈渠道见 [SECURITY.md](SECURITY.md)。

## 开源许可

本项目源代码、本地化词条与文档采用 [MIT License](LICENSE) 开源。

官方图标（`docs/icon.png` 与 `versions/**/assets/solosync/icon.png`）保留全部权利，不在 MIT 授权范围内。具体说明与各文件许可信息见 [TRADEMARKS.md](TRADEMARKS.md)、[REUSE.toml](REUSE.toml) 与 `LICENSES/`。

---

*非 Minecraft 官方产品，未经 Mojang 或 Microsoft 批准或与其相关联。*
