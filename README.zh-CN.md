<div align="center">

<img src="docs/icon.png" alt="SoloSync" width="128" height="128" />

# SoloSync

**消除 Minecraft 单人模式刻失步、实体延迟与动画断层的轻量化同步修复模组。**

[![CI](https://img.shields.io/github/actions/workflow/status/Speechlessmanbilibili/SoloSync/ci.yml?branch=main&style=flat-square&label=CI)](https://github.com/Speechlessmanbilibili/SoloSync/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/Speechlessmanbilibili/SoloSync?style=flat-square&color=3fb950)](https://github.com/Speechlessmanbilibili/SoloSync/releases)
[![License](https://img.shields.io/github/license/Speechlessmanbilibili/SoloSync?style=flat-square&color=2f81f7)](LICENSE)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.12.2%20%7C%201.16.5%20%7C%201.20.1%20%7C%201.21.1%20%7C%2026.1.x%20%7C%2026.3-orange?style=flat-square)](https://github.com/Speechlessmanbilibili/SoloSync/releases)
[![Loaders](https://img.shields.io/badge/Loaders-Fabric%20%7C%20Forge%20%7C%20NeoForge-blueviolet?style=flat-square)](https://github.com/Speechlessmanbilibili/SoloSync/releases)

[English](README.md) | **简体中文**

</div>

---

**SoloSync** 是一款基于 MIT 协议开源的轻量化 Minecraft 模组，旨在彻底消除单人模式下内置服务端与客户端异步运行导致的抖动、实体延迟与动画断层，并顺带修复一系列影响观感与手感的经典原版视觉及插值问题。

- **轻量零额外依赖**：1.16.5 至 26.3 版本无需任何强制第三方前置依赖，仅凭对应加载器自带环境即可运行；1.12.2 Forge 版本以 [MixinBooter](https://github.com/CleanroomMC/MixinBooter) 作为 Mixin 前置，并天然兼容 Cleanroom 加载器。
- **单人与多人友好**：支持单人客户端独立使用与多人服务器双端部署，仅客户端安装即可加入任意原版或模组服务器。
- **完善本地化与配置界面**：内置简体中文（`zh_cn`）、繁体中文（`zh_tw`）、文言文（`lzh`）与英文（`en_us`）四语界面词条，各加载器均提供开箱即用的游戏内配置页。

## 支持版本与下载

可直接前往 [GitHub Releases](https://github.com/Speechlessmanbilibili/SoloSync/releases) 页面获取各版本预构建产物：

| Minecraft 版本 | 支持加载器 | Java 要求 | 备注 |
| --- | --- | --- | --- |
| 1.12.2 | Forge | Java 8 及以上 | 需安装 `MixinBooter`（兼容 Cleanroom） |
| 1.16.5 | Fabric、Forge | Java 8 及以上 | Fabric 版原生兼容 1.16.2～1.16.5 与 Combat Test 8c（`1.16.3-combat.8.c` 与 `1.16_combat-6`） |
| 1.20.1 | Fabric、Forge | Java 17 及以上 | 无强制第三方依赖 |
| 1.21.1 | Fabric、NeoForge | Java 21 及以上 | 无强制第三方依赖 |
| 26.1.2（兼容 26.1.x） | Fabric、NeoForge | Java 25 及以上 | 无强制第三方依赖 |
| 26.3 | Fabric、NeoForge | Java 25 及以上 | 无强制第三方依赖 |

## 核心特性

### 单人同步与低延迟架构

- **客户端与内置服务端交替锁步（含计时器相位对齐）**：在纯单人内置服务端运行稳定时，使服务端与客户端按“服务端 1 刻、客户端 1 刻”严格交替推进，并在消费服务端新刻时同步对齐客户端局部刻计时器相位，消除拍频抖动与相位错位导致的假脱锁；高版本完整适配 `/tick rate`、`/tick freeze` 与 `/tick sprint`，开启局域网联机时自动停用。
- **服务端卡顿自动脱锁与稳定恢复**：当内置服务端低于当前目标刻速发生明显卡顿时，客户端立即脱锁保持流畅帧率与自由视角，待服务端连续稳定无卡顿满 3 秒（可配置）后再自动重新进入锁步。
- **每刻实体同步与零刻对齐模式**：纯单人模式下（自动避开局域网联机与画、物品展示框等静止实体）内置服务端每刻推送实体位置，客户端在刻前排空本地内存回环数据包队列，默认启用零刻同步消除额外滞后，使受击音效、泛红、击退与动作紧密同步，同时对大角度转向自动保留短步平滑过渡以防朝向闪烁。
- **载具去多余插值**：移除矿车与船在原版中额外叠加的强行插值延迟。
- **实体与弹射物生成相位对齐**：修正新生成实体与 AI 发射弹射物在客户端首刻因历史坐标未对齐导致的瞬间回弹。
- **客户端刻后局部刻重算**：在执行过逻辑刻的渲染帧中于刻结束后采用时间守恒算法重算局部刻，并同步推进时间基准避免长期漂移，消除渲染时刻回溯感。
- **下落方块无缝着陆**：下落方块落地转化为静态方块后暂留补绘，原版渲染下等待所属区块段完成网格重建上传后立即释放；检测到 Sodium、Embeddium 或 Rubidium 时自动切换为短时安全留影兜底（不超 65 毫秒），消除着陆瞬间闪空。
- **服务端真实碰撞箱调试显示**：可选配置项 `renderServerHitboxes`，在单人开启原版碰撞箱显示（`F3 + B`）时同屏以绿色线框显示内置服务端实体碰撞箱，便于直观校验同步精度。

### 生物平滑动画与原版视觉修复

- **生物身体与头部平滑转向**：取消原版站立时 15 度跳变阈值，改为每刻缓动追随头部；头部接近注视目标时平滑减速缓停，并支持可选的静止偏航贴合身体配置。
- **恶魂蓄力膨胀与嘴部火球**（`MC-165038`）：恢复并优化自 1.3 起缺失的恶魂发射前蓄力膨胀动画（提供经典增强 `classic_enhanced` 与呼吸脉动 `pulsing` 两种风格，自动避让友好恶魂变体），并修正火球从恶魂嘴部前方生成。
- **凋灵偏航防抖与模型对齐**（`MC-272049`）：修复凋灵远距追击时主身左右高频抖动，并修正凋灵模型脊柱与尾部偏心、副头旋转枢轴偏移、左右副头索引反转与副头旋转缺失局部刻插值等问题。
- **史莱姆挤压插值修复**：修复 1.12.2、1.16.5、1.20.1 与 1.21.1 中史莱姆历史挤压字段（`prevSquishFactor` 或 `oSquish`）赋值顺序倒置导致的挤压动画未插值问题。
- **近战击退同步延迟修复**（`MC-297196`）：解耦服务端冲量标记与首次位移广播，修复近战击退后生物原地迟滞 1～4 刻才飞出的黏手体验。
- **骑乘视角水平零滞后与船转向修复**（`MC-259512`、`MC-122731` 与 `MC-258579`）：消除骑乘载具与坐骑时的水平鼠标 1 刻滞后、划船转向抖动与第三人称头部僵直（1.12.2 覆盖船只插值与第三人称头部惯性恢复）。
- **26.3 分段步进插值抽搐热修**（`MC-311974` 与 `MC-311976`）：针对 26.3 专属修复新版步进插值器的初始刻偏置、先采样后步进顺序错误、重置漏清字段与缺少缓冲刻等问题。
- **背包与坐骑栏 3D 预览丝滑插值**（`MC-265935` 与 `MC-270630`）：将物品栏界面中硬编码的 `1.0F` 局部刻替换为当前帧真实局部刻。
- **轻点潜行与疾跑防视角二次弹跳**（`MC-248973` 与 `MC-159163`）：在本地主动切换潜行或疾跑后的可配置保护时间窗内（`localInputGuardWindowMs`，默认 `150` 毫秒，支持 `50`～`600` 毫秒以适配高延迟多人服）预先过滤服务端滞后回传的个人输入位，同时完整保留着火、隐身、发光与压顶强制爬行等服务端权威状态。
- **移动射击与攻击移动生物防箭矢误反弹**（`MC-280250` 与 `MC-302221`）：在 1.12.2、1.16.5、1.20.1、1.21.1 与 26.1.2 禁止客户端依据滞后幽灵碰撞箱擅自将箭矢本地反弹。
- **1.21.1 附魔台 3D 书本动画修复**（`MC-273464`）：修正 1.21.1 附魔台界面 3D 书本翻页动画在渲染阶段误用错误局部刻导致的卡顿与跳帧问题。
- **疣猪兽攻击与潜影贝转头插值**（`MC-177259` 与 `MC-201952`）：补齐疣猪兽挑头攻击（1.16.5 及以上）与潜影贝转头的帧间连续插值。
- **1.21.1 经验球防抽搐与鱿鱼游动平滑**（`MC-278249` 与 `MC-225422`）：为 1.21.1 经验球补充高频同步与客户端平滑插值，并修复 1.12.2、1.16.5、1.20.1 与 1.21.1 客户端鱿鱼无速度向量导致的游动体态拉扯。

## 多人模式兼容性

本模组仅安装在客户端时即可正常加入任意原版或模组服务器，所有纯客户端渲染与插值改进均会自动生效；若服务端也安装本模组，则可进一步激活服务端侧同步优化：

| 特性 | 仅客户端安装 | 客户端与服务端均安装 |
| --- | --- | --- |
| 单人交替锁步与每刻零刻同步 | 仅单人本地生效 | 仅单人本地生效 |
| 局部刻重算、下落方块无缝着陆与界面 3D 预览插值 | 生效 | 生效 |
| 生物身体平滑跟随、恶魂膨胀、凋灵模型、史莱姆、疣猪兽与潜影贝动画 | 生效 | 生效 |
| 骑乘视角修复、防轻点输入双跳、箭矢防误反弹与 26.3 步进插值热修 | 生效 | 生效 |
| 近战击退防延迟、弹射物首刻同步、生物头部减速、恶魂嘴部火球与凋灵偏航防抖 | 不生效 | 生效 |

## 配置文件与游戏内配置界面

- **NeoForge**（1.21.1、26.1.2 与 26.3）：使用原生 TOML 配置 `config/solosync.toml`，并在游戏内模组列表中直接集成 NeoForge 原生自带配置界面，修改后即时生效。
- **Forge**（1.12.2）：使用原生 Forge 配置 `config/solosync.cfg`，并在游戏内模组列表中直接集成 Forge 原生 `GuiConfig` 配置界面。
- **Forge**（1.16.5 与 1.20.1）：使用原生 TOML 配置 `config/solosync.toml`，并在模组列表提供“配置”入口（1.20.1 优先软兼容 YACL 或 Cloth Config，1.16.5 优先软兼容 Cloth Config，未安装时自动启用内置轻量原生配置页）。
- **Fabric**（1.16.5、1.20.1、1.21.1、26.1.2 与 26.3）：使用 JSON 配置 `config/solosync.json`，并提供 Mod Menu 可选软兼容入口（1.20.1 及以上优先软兼容 YACL 或 Cloth Config，1.16.5 优先软兼容 Cloth Config，未安装时自动启用内置轻量原生配置页）。

<details>
<summary>展开查看 <code>config/solosync.json</code> 完整默认字段参考</summary>

```json
{
  "tickLockstep": true,
  "unlockOnServerLag": true,
  "lockstepRecoverySeconds": 3.0,
  "syncEntityPositionsEveryTick": true,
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
  "fixWitherFarTargetYawJitter": true,
  "fixWitherModelAndHeads": true,
  "interpolateSlimeSquish": true,
  "renderServerHitboxes": false,
  "fixKnockbackSyncDelay": true,
  "fixRidingCameraLagAndBoatJitter": true,
  "fix263StepInterpolationStutter": true,
  "smoothInventoryEntityPreview": true,
  "fixRapidInputPoseDoubleBounce": true,
  "localInputGuardWindowMs": 150,
  "fixMovingProjectileClientDeflection": true,
  "fixScreenRenderPartialTick": true,
  "smoothHoglinAndShulkerAnimations": true,
  "fixExperienceOrbJitter": true,
  "smoothSquidMovement": true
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

```bash
# 运行核心模块单元测试并校验 24 份四语语言文件无漂移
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
```

## 官方下载与防伪校验

SoloSync 的官方预构建产物**仅**发布于本仓库 [GitHub Releases](https://github.com/Speechlessmanbilibili/SoloSync/releases)，自 `v1.0.1` 起同时提供 `SHA256SUMS.txt` 哈希表与 GitHub 官方签发的构建来源证明，可使用以下命令校验任意 JAR 是否为本仓库官方构建：

```bash
gh attestation verify solosync-<mc>-<ver>-<loader>.jar --repo Speechlessmanbilibili/SoloSync
```

更多校验方式与假冒分发反馈渠道见 [SECURITY.md](SECURITY.md)。

## 开源许可与品牌声明

- 本项目源代码以标准 [MIT License](LICENSE) 协议开源。
- 名称 **SoloSync** 与官方图标仅用于标识本仓库官方发布版本；修改后的二次分发或派生分支请更换名称与图标（或明确标注为非官方修改版），详见 [TRADEMARKS.md](TRADEMARKS.md)。
