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

- Immersive landscape with a centered 640x480 logical viewport, component art,
  and live text rendered at device resolution
- The verified Kotlin career engine, with 18 Serie A clubs and 34 matchdays
- Formation, tactics, specific training, opponents, standings, and results
- Transfer market, prices, cash, credit, news, injuries, and suspensions
- Direct-result simulation, playoff resolution, and next-season continuation
- Explicit career and tactic archives; the game never auto-loads a career
- Supplied club crests loaded by logical asset ID

The [Manager visual manifest](app/src/main/assets/visual/manifest.json) records
original resource metadata beside the replacements. The visual asset generator
validates the supplied crests without rewriting them. Unmapped records are not
runtime assets. The native UI still requires screen-by-screen verification
against DOS and final career and device acceptance.

The [Manager visual specification](docs/manager-visual-spec.json) pins the
independent art inputs used by `tools\preview_manager_v1_review.py`. The offline
proof includes higher-density Hub illustrations and bonus portrait art. The
Android build uses the independent Hub tiles with live captions, and renders
the reviewed TV camera and market safe as vector drawables. The bonus portrait
is still preview-only. Packaged V1 font families include their SIL Open Font
License.

## Android validation

On a disposable emulator, install both debug APKs built with
`:app:assembleDebug :app:assembleDebugAndroidTest`. Run the first two checks in
order; the second reads and removes the test saves written by the first.
The last check uses a playoff archive prepared by the Kotlin engine and
exercises the finale and rollover through touch:

```powershell
adb -s emulator-5580 shell am instrument -w -e gameplay true it.pccalcio.manager.test/it.pccalcio.manager.ui.VisualAssetsCheck
adb -s emulator-5580 shell am instrument -w -e gameplay reload it.pccalcio.manager.test/it.pccalcio.manager.ui.VisualAssetsCheck
adb -s emulator-5580 shell am instrument -w -e gameplay finale it.pccalcio.manager.test/it.pccalcio.manager.ui.VisualAssetsCheck
```

Each check must print `OK:`. These are touch and persistence smoke tests, not
an end-to-end season run or a visual parity check. The unavailable-goalkeeper
preflight and tied direct-result playoff still differ from stock DOS.

## Scope

The 1994/95 original contains no playable Coppa Italia or European cups in the
manager mode. Cup references belong to historical information and palmarès.

This repository is for a private/personal reconstruction. Confirm rights and
distribution terms before publishing original-derived data or graphics.
