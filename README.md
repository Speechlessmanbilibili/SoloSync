<div align="center">

<img src="docs/icon.png" alt="SoloSync" width="128" height="128" />

# SoloSync

**Eliminate singleplayer tick desync, entity lag, and animation stutter in Minecraft.**

[![CI](https://img.shields.io/github/actions/workflow/status/Speechlessmanbilibili/SoloSync/ci.yml?branch=main&style=flat-square&label=CI)](https://github.com/Speechlessmanbilibili/SoloSync/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/Speechlessmanbilibili/SoloSync?style=flat-square&color=3fb950)](https://github.com/Speechlessmanbilibili/SoloSync/releases)
[![License](https://img.shields.io/github/license/Speechlessmanbilibili/SoloSync?style=flat-square&color=2f81f7)](LICENSE)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.12.2%20%7C%201.16.5%20%7C%201.20.1%20%7C%201.21.1%20%7C%2026.1.x%20%7C%2026.3-orange?style=flat-square)](https://github.com/Speechlessmanbilibili/SoloSync/releases)
[![Loaders](https://img.shields.io/badge/Loaders-Fabric%20%7C%20Forge%20%7C%20NeoForge-blueviolet?style=flat-square)](https://github.com/Speechlessmanbilibili/SoloSync/releases)

**English** | [简体中文](README.zh-CN.md)

</div>

---

**SoloSync** is a lightweight, MIT-licensed Minecraft mod that synchronizes the client and integrated server in singleplayer to remove thread beat jitter, entity latency, and choppy animations, while also fixing a collection of long-standing vanilla visual and interpolation bugs.

- **Zero required third-party dependencies** on Minecraft 1.16.5 through 26.3 (1.12.2 Forge uses [MixinBooter](https://github.com/CleanroomMC/MixinBooter) and is natively compatible with Cleanroom).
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

## Features

### Singleplayer Sync & Low-Latency Pipeline

- **Alternating Client–Server Tick Lockstep with Phase Alignment**: Keeps the integrated server and client ticking in strict 1:1 alternation while aligning the client timer phase whenever a server tick is consumed, eliminating beat jitter and false phase-mismatch unlocks; supports `/tick rate`, `/tick freeze`, and `/tick sprint` on modern versions, and automatically disables when opened to LAN.
- **Automatic Lag Unlock & Steady Recovery**: Immediately unlocks the client when the integrated server falls behind target tick rate so framerate and camera movement stay smooth, then re-engages lockstep after 3 seconds (configurable) of consecutive lag-free ticks.
- **Every-Tick Entity Sync & Zero-Tick Alignment**: Broadcasts entity updates every tick in pure singleplayer (automatically skipping LAN worlds and static hanging entities such as paintings and item frames) and flushes the local in-memory loopback packet queue right before each client tick, syncing knockback, hit flashes, sounds, and movement on the same tick while preserving short-step easing on large yaw turns.
- **Zero Extra Vehicle Lerp**: Removes the extra forced interpolation lag added by vanilla minecarts and boats.
- **Entity & Projectile Spawn Phase Alignment**: Aligns initial previous-tick positions and rotations on spawn so newly spawned entities and AI projectiles never snap back from an outdated origin on their first frame.
- **Time-Conserving Post-Tick Partial Tick Recalculation**: Recomputes frame `partialTick` right after client ticks finish while advancing the clock reference conservatively to prevent long-term drift.
- **Seamless Falling Block Landing**: Holds landed falling blocks in a lightweight overlay until their vanilla chunk section finishes rebuilding and uploading, or automatically uses a short bounded safety hold (`<= 65 ms`) when Sodium, Embeddium, or Rubidium is installed.
- **Server Hitbox Debug Overlay**: Optional `renderServerHitboxes` setting draws true integrated-server entity hitboxes in green whenever vanilla hitboxes (`F3 + B`) are enabled in singleplayer.

### Smooth Mob Animations & Vanilla Visual Fixes

- **Smooth Mob Body & Head Rotation**: Replaces vanilla's abrupt 15-degree standing body snap with continuous per-tick easing, adds gradual head deceleration when approaching the look target, and supports optional yaw-follows-body idle alignment.
- **Ghast Charge Swell & Mouth-Level Fireballs** (`MC-165038`): Restores and refines the Ghast pre-fire swelling animation (`classic_enhanced` and `pulsing` styles, automatically excluding friendly Ghast variants) and spawns fireballs cleanly in front of the mouth.
- **Wither Yaw Stabilization & Model Alignment** (`MC-272049`): Eliminates far-target body yaw oscillation, centers the off-axis ribcage and tail, fixes side-head rotation pivots, corrects swapped left/right side-head mapping, and interpolates side-head turning.
- **Slime Squish Interpolation**: Fixes the reversed previous-squish update order in 1.12.2–1.21.1 (`prevSquishFactor` / `oSquish`) so Slime squish animates smoothly between ticks.
- **Melee Knockback Delay Fix** (`MC-297196`): Eliminates the 1–4 tick hesitation before struck mobs start moving after receiving melee knockback.
- **Riding Camera Lag & Boat Fixes** (`MC-259512`, `MC-122731`, `MC-258579`): Eliminates horizontal 1-tick mouse lag while riding, boat turning stutter, and stiff third-person head turning (on 1.12.2, covers boat lerp and third-person player head inertia).
- **26.3 Step Interpolation Stutter Hotfix** (`MC-311974`, `MC-311976`): Fixes initial-tick bias, sample-before-step ordering, incomplete reset state, and buffer-tick gaps in 26.3's step interpolator.
- **Smooth Inventory & Mount 3D Entity Preview** (`MC-265935`, `MC-270630`): Replaces the hardcoded `1.0F` partial tick in inventory entity rendering with the real frame partial tick.
- **Rapid Sneak/Sprint Input Double-Bounce Guard** (`MC-248973`, `MC-159163`): Filters stale server echo-backs of local crouch/sprint flags inside a configurable input window (`localInputGuardWindowMs`, default `150` ms, range `50`–`600` ms for high-ping servers) without overriding authoritative server states (burning, invisibility, glowing, forced crawling).
- **Moving Projectile False Deflection Fix** (`MC-280250`, `MC-302221`): Prevents the client on 1.12.2–26.1.2 from locally bouncing arrows off stale entity hitboxes while shooting on the move.
- **1.21.1 Enchanting Table Book Animation Fix** (`MC-273464`): Fixes choppy 3D enchanting book animation caused by passing the wrong delta tick during screen rendering.
- **Hoglin Attack & Shulker Head Interpolation** (`MC-177259`, `MC-201952`): Adds smooth frame interpolation to Hoglin headbutt attacks (1.16.5+) and Shulker head turns.
- **1.21.1 Experience Orb & Squid Smoothing** (`MC-278249`, `MC-225422`): Smooths 1.21.1 XP orb jitter and restores fluid client-side squid turning across 1.12.2–1.21.1.

## Multiplayer Compatibility

SoloSync can be installed on the **client only** when joining any vanilla or modded server; installing it on the server as well unlocks server-side sync improvements:

| Feature Group | Client Only | Client & Server |
| --- | --- | --- |
| Singleplayer lockstep & zero-tick entity sync | Singleplayer only | Singleplayer only |
| Post-tick partial tick, seamless falling blocks & inventory 3D preview | Active | Active |
| Mob body smoothing, Ghast swell, Wither model, Slime, Hoglin & Shulker animations | Active | Active |
| Riding camera fixes, rapid input guard, arrow deflection guard & 26.3 interpolation hotfix | Active | Active |
| Knockback delay fix, projectile spawn sync, mob head easing, Ghast mouth fireball & Wither yaw stabilization | Inactive | Active |

## Configuration & In-Game UI

- **NeoForge (1.21.1, 26.1.2, 26.3)**: Native `config/solosync.toml` with built-in NeoForge `ConfigurationScreen` integration.
- **Forge (1.12.2)**: Native `config/solosync.cfg` with built-in Forge `GuiConfig` screen in the Mods menu.
- **Forge (1.16.5, 1.20.1)**: Native `config/solosync.toml` with a Mods menu Config screen (soft-compatible with YACL on 1.20.1 and Cloth Config on 1.16.5/1.20.1, with a built-in fallback screen when neither is installed).
- **Fabric (1.16.5, 1.20.1, 1.21.1, 26.1.2, 26.3)**: `config/solosync.json` with optional Mod Menu integration (soft-compatible with YACL on 1.20.1+ and Cloth Config on all Fabric versions, with a built-in fallback screen).

<details>
<summary>Default <code>config/solosync.json</code> reference</summary>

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

```bash
# Run core unit tests & verify all 24 localization files match i18n/
(cd core && ./gradlew check)

# Regenerate all 24 localization files from i18n/
(cd core && ./gradlew syncLang)

# Build target Minecraft versions using the bundled Gradle wrappers
(cd versions/1.12.2 && ./gradlew :forge:build)
(cd versions/1.16.5 && ./gradlew :fabric:build :forge:build)
(cd versions/1.20.1 && ./gradlew :fabric:build :forge:build)
(cd versions/1.21.1 && ./gradlew :fabric:build :neoforge:build)
(cd versions/26.1.2 && ./gradlew :fabric:build :neoforge:build)
(cd versions/26.3 && ./gradlew :fabric:build :neoforge:build)
```

## Official Downloads & Authenticity

Official builds are published **only** on [GitHub Releases](https://github.com/Speechlessmanbilibili/SoloSync/releases), accompanied by `SHA256SUMS.txt` and GitHub Build Provenance Attestations (starting from `v1.0.1`). You can verify any downloaded JAR with:

```bash
gh attestation verify solosync-<mc>-<ver>-<loader>.jar --repo Speechlessmanbilibili/SoloSync
```

See [SECURITY.md](SECURITY.md) for verification details and reporting impersonated builds.

## License & Branding

- Source code is licensed under the standard [MIT License](LICENSE).
- The **SoloSync** name and official icon identify official releases from this repository; modified forks must use distinct branding or clearly indicate unofficial derivation. See [TRADEMARKS.md](TRADEMARKS.md) for details.
