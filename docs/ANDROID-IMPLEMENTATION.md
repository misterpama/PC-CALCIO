# Android implementation

## Current native slice

- Landscape-only immersive fullscreen.
- Original 640x480 logical coordinates, uniformly scaled without distortion.
- Safe-area/cutout margins and enlarged invisible touch targets.
- Editable 1994/95 season JSON: 19 teams, 385 players, 315 league fixtures.
- Native Java result, standings, incident, finance, formation, tactic, training,
  transfer, playoff, and next-season rules.
- Manager hub plus formation, tactics, opponents, standings, results, buy, sell,
  cash, decisions, and news views.
- Local career save in app-private storage, loaded automatically on launch.
- `Gioca` bypasses the original match-type selector and completes the current
  round by direct result simulation.
- Coppa Italia and European cups are intentionally excluded as playable modes:
  the original 1994/95 manager contains them only as palmarès/history data.
- Eighteen decoded original team crests are packaged and rendered at their
  original aspect ratio.

## Validation

- The Java engine is differentially tested against the recovered Milan-Genoa
  fixture for `5-2`, goal events, discipline, RNG seed, and Milan finance.
- Formation/tactics/training/transfer/price mutations are covered.
- The season boundary is covered by a tied two-team leaderboard and the
  original 5-4 playoff-penalty resolution.
- The Python research suite remains at 45 passing tests.
- A pure-Java viewport test covers 4:3 letterboxing and display-cutout safety.
- Android debug and minified release APKs build successfully with Gradle 8.9.
- Android lint passes.
- A Pixel 6 emulator test verified app launch, 640x480 fullscreen layout,
  direct completion of a nine-match round, save, process restart, and automatic
  restore at the next round.

## Next implementation target

Replace the provisional drawn secondary surfaces with final reconstructed
artwork and complete any newly observed visual/dialog edge cases. The remaining
work is visual fidelity, not the core manager engine or Android packaging.

Build outputs:

- `app\build\outputs\apk\debug\app-debug.apk`
- `app\build\outputs\apk\release\app-release-unsigned.apk`
