<div align="center">

<img src="docs/icon.png" alt="SoloSync" width="128" height="128" />

# SoloSync

**Eliminate singleplayer tick desync, entity lag, and animation stutter in Minecraft.**

[![CI](https://img.shields.io/github/actions/workflow/status/Speechlessmanbilibili/SoloSync/ci.yml?branch=main&style=flat-square&label=CI)](https://github.com/Speechlessmanbilibili/SoloSync/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/Speechlessmanbilibili/SoloSync?style=flat-square&color=3fb950)](https://github.com/Speechlessmanbilibili/SoloSync/releases)
[![License](https://img.shields.io/github/license/Speechlessmanbilibili/SoloSync?style=flat-square&color=2f81f7)](LICENSE)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.12.2%20%7C%201.16.5%20%7C%201.20.1%20%7C%201.21.1%20%7C%2026.1.x%20%7C%2026.3%20%7C%2026.4-orange?style=flat-square)](https://github.com/Speechlessmanbilibili/SoloSync/releases)
[![Loaders](https://img.shields.io/badge/Loaders-Fabric%20%7C%20Forge%20%7C%20NeoForge-blueviolet?style=flat-square)](https://github.com/Speechlessmanbilibili/SoloSync/releases)

**English** | [简体中文](README.zh-CN.md)

</div>

---

**SoloSync** is a lightweight, MIT-licensed Minecraft mod that synchronizes the client and integrated server in singleplayer to remove thread beat jitter, entity latency, and choppy animations, while also fixing a collection of long-standing vanilla visual and interpolation bugs.

- **Zero required third-party dependencies** on Minecraft 1.16.5 through 26.4 (1.12.2 Forge uses [MixinBooter](https://github.com/CleanroomMC/MixinBooter) and is natively compatible with Cleanroom).
- **Client-only friendly** on vanilla and modded multiplayer servers, with optional server-side enhancements when installed on both sides.
- **Full localization & in-game config UI** in English (`en_us`), Simplified Chinese (`zh_cn`), Traditional Chinese (`zh_tw`), and Classical Chinese (`lzh`).

## Supported Versions & Downloads

Download prebuilt JARs from the [GitHub Releases](https://github.com/Speechlessmanbilibili/SoloSync/releases) page:

| Minecraft Version | Loaders | Java Requirement | Notes |
| --- | --- | --- | --- |
| 1.12.2 | Forge | Java 8+ | Requires MixinBooter (Cleanroom compatible) |
| 1.16.5 | Fabric, Forge | Java 8+ | Fabric JAR also supports 1.16.2–1.16.5 & Combat Test 8c (`1.16.3-combat.8.c` / `1.16_combat-6`) |
| 1.20.1 | Fabric, Forge | Java 17+ | No required dependencies |
| 1.21.1 | Fabric, NeoForge | Java 21+ | No required dependencies |
| 26.1.2 (26.1.x) | Fabric, NeoForge | Java 25+ | No required dependencies |
| 26.3 | Fabric, NeoForge | Java 25+ | No required dependencies |
| 26.4 | Fabric, NeoForge | Java 25+ | No required dependencies |

## Features

### Singleplayer Sync & Low-Latency Pipeline

- **Alternating Client–Server Tick Lockstep & Nanosecond Phase-Locked Timer**: Keeps the integrated server and client ticking in strict 1:1 alternation while driving continuous nanosecond phase-locked `partialTick` interpolation (`nanosecondPhaseLockedTimer`), eliminating beat jitter and high-refresh-rate speed sawtooth on non-multiple-of-20 Hz monitors (such as 144 Hz and 165 Hz); supports `/tick rate`, `/tick freeze`, and `/tick sprint` on modern versions, and automatically disables when opened to LAN.
- **Zero-Wait Dynamic Lead Input Engine** (`lowLatencyLeadInput`, default `true`): Full 7-version zero-blocking low-latency pipeline; once singleplayer lockstep stabilizes, it dynamically computes a lead window (1.5–22 ms) from live server MSPT, dispatches discrete inputs (attack, place, mine, container interact, shield, bow) at the end of a render frame ahead of each tick boundary, and asynchronously wakes the integrated server on another core—with 0 ms client blocking and 100% single-clock rendering, keeping full 240 Hz, VSync, heavy shaders, and uncapped 400–1000 FPS 1% lows untouched while cutting discrete and knockback start latency to ~30 ms and keeping mob AI movement fresh at 2–10 ms.
- **Automatic Lag Unlock & Steady Recovery**: Immediately unlocks the client when the integrated server falls behind target tick rate so framerate and camera movement stay smooth, then re-engages lockstep after 3 seconds (configurable) of consecutive lag-free ticks.
- **Post-Tick Deferred Entity Sync, Smart Type-Aware Overload LOD & Zero-Tick Alignment**: Defers singleplayer entity position broadcast until after entity ticking (`deferEntitySyncAfterTick`, 1.16.5–26.3; natively fixed in 26.4) to eliminate the inherent 1-tick pipeline lag; combines smart Entity Type Routing & Overload LOD (`entitySyncLod`)—keeping all normal mobs at full-range 1-tick sync up to the active mob density budget (`entitySyncLodDensityBudget`, default `100`), routing items and XP orbs to 2-tick (16 blocks) / 4-tick (32 blocks) and grounded arrows to vanilla 20-tick, and smoothly engaging distance-priority tiering only when active mobs exceed the budget or server MSPT exceeds 60%, while preserving vanilla forced-teleport cadence and skipping LAN worlds and static hanging entities.
- **Zero Extra Vehicle Lerp & Entity/Projectile Spawn Phase Alignment**: Removes vanilla minecart/boat extra forced interpolation delay and aligns initial previous-tick positions and rotations on spawn so newly spawned entities and AI projectiles never snap back on their first frame.
- **Time-Conserving Post-Tick Partial Tick Recalculation**: Recomputes frame `partialTick` right after client ticks finish while advancing the clock reference conservatively to prevent long-term drift.
- **Two-Phase Seamless Falling Block Landing**: Holds landed falling blocks in a lightweight overlay until the exact vanilla chunk section mesh compiled after landing finishes uploading (and cleans up promptly on chunk unload), or automatically uses a short bounded safety hold (`<= 65 ms`) when Sodium, Embeddium, or Rubidium is installed.
- **Debug Overlays & F3 Sync Telemetry**: Optional `renderServerHitboxes` draws true integrated-server entity hitboxes in green under `F3 + B`, and optional `showDebugSyncHud` appends a compact F3 telemetry line displaying lockstep/lead mode (`LOCKED(LEAD ...)` / `LOCKED` / `UNLOCKED`), MSPT, phase error, unlock count, and live LOD density tier.

### Smooth Mob Animations & Vanilla Visual Fixes

- **Smooth Mob Body, Head & Skeleton Strafing Rotation** (`MC-121706`): Replaces vanilla's abrupt 15-degree standing body snap with continuous per-tick easing, adds gradual head deceleration when approaching the look target, supports optional yaw-follows-body idle alignment, and fixes skeleton head snapping while strafing.
- **Ghast Charge Swell, Mouth-Level Fireballs & Smooth Flight** (`MC-165038`, `MC-185626`): Restores and refines the Ghast pre-fire swelling animation (`classic_enhanced` and `pulsing` styles, automatically excluding friendly Ghast variants), spawns fireballs cleanly in front of the mouth, and distributes periodic 2–6 tick flight impulse bursts into smooth per-tick thrust on 1.16.5–26.4 while preserving total impulse and average speed.
- **Goat Ramming, Hoglin Attack & Shulker Head Interpolation** (`MC-177259`, `MC-201952`): Adds smooth frame interpolation to Goat ramming head-lowering (1.20.1–26.4), Hoglin headbutt attacks (1.16.5+), and Shulker head turns.
- **Wither Yaw Stabilization & Model Alignment** (`MC-272049`): Eliminates far-target body yaw oscillation, centers the off-axis ribcage and tail, fixes side-head rotation pivots, corrects swapped left/right side-head mapping, and interpolates side-head turning.
- **Slime Squish, Melee Knockback Delay & Riding Camera Fixes** (`MC-297196`, `MC-259512`, `MC-122731`, `MC-258579`): Fixes Slime squish interpolation (1.12.2–1.21.1), eliminates the 1–4 tick melee knockback hesitation (1.12.2–26.3; fixed natively in 26.4), and eliminates horizontal 1-tick riding camera lag, boat turning stutter, and stiff third-person head turning (1.12.2–26.1.2).
- **26.3/26.4 Step Interpolation, `/tick step` & Backported 26.4 Sync Fixes** (`MC-311974`, `MC-311976`, `MC-311292`, `MC-311328`, `MC-302022`, `MC-93533`, `MC-311195`, `MC-311994`, `MC-312035`, `MC-313885`, `MC-311883`, `MC-311727`, `MC-311788`, `MC-299060`): Fixes 26.3 step-interpolation stutter and 26.3/26.4 frozen `/tick step` snapback; backports deterministic XP orb lava bounce (`1.12.2–26.3`), armor stand first-tick spawn rotation alignment (`1.12.2–26.3`), 26.3 delayed block-break progress sync, 26.3/26.4 Creative-to-Survival stale 5-tick break cooldown cleanup, 26.3 mob crowd path-stuck jitter fix, 26.3 fast-motion ghost-block support-block sync, and 26.1.2/26.3 item frame teleport/rotation tracking sync.
- **26.x Display Entity Interpolation Sync** (`MC-295859`, `MC-280245`): Protects `teleport_duration` from zero-tick flattening, computes exact tick-boundary interpolation progress instead of frame-rate-dependent cached progress, and resets transformation start ticks cleanly on continuous or mid-animation updates (26.1.2–26.4).
- **Pause/Resume Jump, Rotation-Packet Lerp, Trig Overflow & Static Entity Teleport Fixes** (`MC-142160`, `MC-266656`, `MC-255263`, `MC-199467`, `MC-245895`, `MC-44654`): Eliminates single-frame scene jumps on singleplayer pause/resume (1.12.2–1.20.1), prevents rotation-only packets from breaking position lerp (1.16.5–1.20.1), prevents trig integer overflow from freezing long-lived entity animations and view bobbing (1.12.2–1.21.1), and restores client updates when End Crystals or Area Effect Clouds are pushed or teleported (1.12.2–26.1.2).
- **Spawner Spin, Cape Spawn, 1.16.5 Elytra & Swim Pitch Fixes** (`MC-111339`, `MC-238971`, `MC-127749`, `MC-194080`, `MC-262804`): Fixes double-delta jitter on spawners and trial spawners (all versions), first-tick cape snap on spawn/respawn (all versions), 1.16.5 cape partial-tick interpolation and FPS-dependent elytra jitter, and 1.16.5–1.20.1 swimming pitch interpolation.
- **UI Preview, Input Guard, Projectiles & Legacy Version Fixes** (`MC-265935`, `MC-270630`, `MC-248973`, `MC-159163`, `MC-280250`, `MC-302221`, `MC-121719`, `MC-105139`, `MC-273464`, `MC-278249`, `MC-225422`): Smooths inventory/mount 3D previews, guards rapid sneak/sprint inputs (`localInputGuardWindowMs`, default `150` ms, range `50`–`600` ms), prevents moving-arrow false client deflection (1.12.2–26.1.2), fixes 1.12.2 enchanting book and entity head lerp, fixes 1.21.1 enchanting book and XP orb jitter, and smooths squid movement (1.12.2–1.21.1).

## Multiplayer Compatibility

SoloSync can be installed on the **client only** when joining any vanilla or modded server; installing it on the server as well unlocks server-side sync improvements:

| Feature Group | Client Only | Client & Server |
| --- | --- | --- |
| Singleplayer lockstep, server phase-locking, zero-wait lead input, smart LOD, zero-tick entity sync & pause jump fix | Singleplayer only | Singleplayer only |
| Nanosecond client timer, post-tick partial tick, two-phase falling blocks, F3 telemetry & inventory 3D preview | Active | Active |
| Mob body smoothing, Ghast swell, Goat/Hoglin/Shulker/Slime/Wither models, spawner/cape/elytra/swim & trig overflow fixes | Active | Active |
| Riding camera, rapid input guard, arrow deflection, rotation-packet lerp, creative-to-survival break delay, armor stand spawn rotation, 26.x Display & 26.3 interpolation fixes | Active | Active |
| Knockback delay fix, projectile spawn sync, mob head easing, skeleton strafing, Ghast mouth fireball & smooth flight, static entity teleport, Wither yaw stabilization, XP orb lava sync, 26.3 delayed block-break & crowd path-stuck fixes, ghost-block & item frame sync | Inactive | Active |

## Configuration & In-Game UI

All configuration screens are driven by a unified schema (`SoloSyncConfigSchema`) with isolated draft editing and one-click **Reset to Defaults**:

- **NeoForge (1.21.1, 26.1.2, 26.3, 26.4)**: Native `config/solosync.toml` with built-in NeoForge `ConfigurationScreen` integration.
- **Forge (1.12.2)**: Native `config/solosync.cfg` with built-in Forge `GuiConfig` screen in the Mods menu.
- **Forge (1.16.5, 1.20.1)**: Native `config/solosync.toml` with a Mods menu Config screen (soft-compatible with YACL on 1.20.1 and Cloth Config on 1.16.5/1.20.1, with a built-in fallback screen when neither is installed).
- **Fabric (1.16.5, 1.20.1, 1.21.1, 26.1.2, 26.3, 26.4)**: `config/solosync.json` with optional Mod Menu integration (soft-compatible with YACL on 1.20.1+ and Cloth Config on all Fabric versions, with a built-in fallback screen).

<details>
<summary>Default <code>config/solosync.json</code> reference</summary>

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

## Project Structure & Building from Source

SoloSync separates pure Java 8 algorithms from version-specific loader modules:

- `core/` — Minecraft-independent Java 8 state machines, math utilities, config model, JUnit 5 unit tests, and `syncLang` / `checkLang` i18n tooling.
- `i18n/` — Single source of truth for all four localizations (`en_us`, `zh_cn`, `zh_tw`, `lzh`) plus minimal per-version overrides.
- `versions/1.12.2/` — Forge + MixinBooter module (Gradle 8.13, Java 8 toolchain).
- `versions/1.16.5/` — `common`, `fabric`, and `forge` modules (Gradle 8.13, Java 8 toolchain).
- `versions/1.20.1/` — `common`, `fabric`, and `forge` modules (Gradle 8.13, Java 17).
- `versions/1.21.1/` — `common`, `fabric`, and `neoforge` modules (Gradle 8.13, Java 21).
- `versions/26.1.2/` — `common`, `fabric`, and `neoforge` modules (Gradle 9.5.1, Java 25).
- `versions/26.3/` — `common`, `fabric`, and `neoforge` modules (Gradle 9.5.1, Java 25).
- `versions/26.4/` — `common`, `fabric`, and `neoforge` modules (Gradle 9.8.2, Java 25).

```bash
# Run core unit tests & verify all 28 localization files match i18n/
(cd core && ./gradlew check)

# Regenerate all 28 localization files from i18n/
(cd core && ./gradlew syncLang)

# Build target Minecraft versions using the bundled Gradle wrappers
(cd versions/1.12.2 && ./gradlew :forge:build)
(cd versions/1.16.5 && ./gradlew :fabric:build :forge:build)
(cd versions/1.20.1 && ./gradlew :fabric:build :forge:build)
(cd versions/1.21.1 && ./gradlew :fabric:build :neoforge:build)
(cd versions/26.1.2 && ./gradlew :fabric:build :neoforge:build)
(cd versions/26.3 && ./gradlew :fabric:build :neoforge:build)
(cd versions/26.4 && ./gradlew :fabric:build :neoforge:build)
```

## Official Downloads & Authenticity

Official builds are published **only** on [GitHub Releases](https://github.com/Speechlessmanbilibili/SoloSync/releases), accompanied by `SHA256SUMS.txt` and GitHub Build Provenance Attestations (starting from `v1.0.1`). You can verify any downloaded JAR with:

```bash
gh attestation verify solosync-<mc>-<ver>-<loader>.jar --repo Speechlessmanbilibili/SoloSync
```

See [SECURITY.md](SECURITY.md) for verification details and reporting impersonated builds.

## License & Branding

- Source code, localizations, and documentation are licensed strictly under the standard [MIT License](LICENSE) (`MIT`) with no extra code restrictions.
- Official icon artwork (`docs/icon.png` and `versions/**/assets/solosync/icon.png`) is excluded from MIT and remains All Rights Reserved to prevent impersonation; file-level copyright and license boundaries (including upstream Apache-2.0 Gradle Wrapper files) are declared in [REUSE.toml](REUSE.toml) and `LICENSES/`. See [TRADEMARKS.md](TRADEMARKS.md) for branding and anti-impersonation guidelines.
