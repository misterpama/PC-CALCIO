# PC Calcio 1994/95 Android

Native Android reconstruction of the 1994/95 PC Calcio manager mode.

## Build

Requirements:

- JDK 17
- Android SDK 35 and Build Tools 35

Build the debug APK:

```powershell
.\gradlew.bat :app:assembleDebug
```

Build the release APK:

```powershell
.\gradlew.bat :app:assembleRelease
```

## Implemented

- Landscape-only immersive 640x480 logical rendering
- 19 teams, 385 players, and 315 Serie A fixtures
- Formation, tactics, specific training, opponents, standings, and results
- Transfer market, prices, cash, credit, news, injuries, and suspensions
- Direct-result simulation, playoff resolution, and next-season continuation
- Local career save/load
- Supplied club crests loaded by logical asset ID

The [Manager visual manifest](app/src/main/assets/visual/manifest.json) records
original resource metadata beside the replacements. The visual asset generator
validates the supplied crests without rewriting them. Unmapped records are not
runtime assets. The existing Android UI is not a verified visual match.

The [Manager visual specification](docs/manager-visual-spec.json) pins the
independent art inputs used by `tools\preview_manager_v1_review.py`. The offline
proof uses higher-density Hub illustrations and bonus portrait art, plus the
revised vector TV camera and market safe. These revisions are not in the APK;
the manifest still describes the packaged draft artwork separately.

## Scope

The 1994/95 original contains no playable Coppa Italia or European cups in the
manager mode. Cup references belong to historical information and palmarès.

This repository is for a private/personal reconstruction. Confirm rights and
distribution terms before publishing original-derived data or graphics.
