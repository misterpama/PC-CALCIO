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
runtime assets. The native UI was reviewed screen by screen against DOS.
Physical-device acceptance is separate from the emulator checks below.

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
The career checks start from live Manager setup and drive the Android
controls; the single-manager run saves after matchday 17 and resumes in a
new process. The two-manager run reaches a naturally tied playoff.

```powershell
adb -s emulator-5580 shell am instrument -w -e gameplay true it.pccalcio.manager.test/it.pccalcio.manager.ui.VisualAssetsCheck
adb -s emulator-5580 shell am instrument -w -e gameplay reload it.pccalcio.manager.test/it.pccalcio.manager.ui.VisualAssetsCheck
adb -s emulator-5580 shell am instrument -w -e gameplay career-start it.pccalcio.manager.test/it.pccalcio.manager.ui.VisualAssetsCheck
adb -s emulator-5580 shell am force-stop it.pccalcio.manager
adb -s emulator-5580 shell am instrument -w -e gameplay career-resume it.pccalcio.manager.test/it.pccalcio.manager.ui.VisualAssetsCheck
adb -s emulator-5580 shell am instrument -w -e gameplay career-shared it.pccalcio.manager.test/it.pccalcio.manager.ui.VisualAssetsCheck
```

Each check must print `OK:`. The career runs cover all 34 matchdays, final
standings, and kickoff in the following season. An unavailable starting
goalkeeper blocks kickoff until replaced, and a level direct-result playoff
uses the stock deciding goal rather than a penalty shootout.

## Scope

The 1994/95 original contains no playable Coppa Italia or European cups in the
manager mode. Cup references belong to historical information and palmarès.

This repository is for a private/personal reconstruction. Confirm rights and
distribution terms before publishing original-derived data or graphics.
