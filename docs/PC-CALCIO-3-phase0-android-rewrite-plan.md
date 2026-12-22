# PC Calcio 3 - Phase 0 Android rewrite specification

## 1. Objective

Define the complete scope, evidence, acceptance criteria, and delivery gates for
a from-scratch Android rewrite of the supplied PC Calcio 3 package.

The target is an installable APK whose behavior, screens, assets, data, timing,
inputs, and game rules are reproduced from recovered original behavior, except
for approved product deviations recorded in this document. The final
application must not depend on DOSBox, a DOS executable, emulation, or a
runtime translation layer. All replacement game code and editable data formats
must be available as source.

Phase 0 defines the work. It does not implement the game.

## 2. What exists today

| Area | Evidence state | Consequence |
|---|---|---|
| Original source code | Absent | The game must be specified by static analysis, asset decoding, and controlled reference runs. |
| Original file inventory | Verified: 158 files, hashes recorded | The supplied package is a stable but not independently authenticated reference. |
| One selector screen | Reconstructed from static code and source assets | This is only a proof of concept, not a complete UI slice. |
| Team name/crest mapping | Verified for 18 season teams | A canonical data importer can be implemented later. |
| Match mode behavior | Play/watch/result-only control flow verified statically | Exact Italian control captions and runtime transitions still need reference capture. |
| Playable match engine | Excluded by approved scope | Movement, physics, visuals, joystick/gamepad, and watch mode are reference-only. |
| Result-only simulation | Unknown | Random state, result generation, goals/cards/injuries, and career side effects remain to be recovered. |
| Complete manager engine | Partially evidenced by UI strings | Finance, transfers, injuries, training, stadium pricing, and progression formulas remain unknown. |
| Complete screen inventory | Not yet observable from static data alone | DOSBox reference sessions are required for every reachable screen and modal. |
| Android application | Not started | No APK milestone has been completed. |

## 3. Definition of "identical"

A feature may be called identical only when all applicable criteria below are
met:

1. **Content:** the same visible text, values, choices, assets, and ordering.
2. **Navigation:** the same state transition and return behavior.
3. **Input:** equivalent in-game actions and menu behavior. Android touch is
   the primary input; keyboard, joystick, and gamepad are compatibility
   inputs, never mandatory hardware.
4. **Rules:** the same accepted/rejected actions and edge-case outcomes.
5. **Determinism:** the same result for the same captured initial state, inputs,
   clock boundary, and random seed.
6. **Presentation:** the same 640x480 logical coordinates, palette, sprite
   timing, audio trigger, and modal behavior.
7. **Persistence:** import/export or documented migration for generated career
   and match state.
8. **Traceability:** every comparison links to a source requirement and
   reference artifact.

Anything below that evidence level is a documented approximation, not an
identical implementation.

An approved product deviation is not a fidelity defect, but it must be stated
in the requirements and final compatibility report.

## 3.1 Approved Android product deviations

| ID | Original behavior | Android decision | Impact |
|---|---|---|---|
| DEV-001 | In an active championship, `PCMANAG` opens an intermediate match-type window offering interactive play, watched/televised play, or direct result. | Android removes the entire intermediate window. Pressing **Gioca** immediately runs the original result-only simulation, with no mode choice and no joystick/input check. | `Carica` only restores career state and is unrelated to match selection. The Android flow is manager hub → direct result → manager hub. |
| DEV-002 | The DOS main menu offers history, archive, friendly match, coach mode, and manager mode. | The Android landing screen is a **season selector**. Initially it contains only `1994/95`; selecting it enters Campionato Manager. Additional seasons may be added later. | All original main-menu branches except Campionato Manager are out of scope. Future seasons must be added as data/configuration. |
| DEV-003 | The original manager mode contains a result path plus optional playable/watch match paths. | The Android manager contains all manager functionality, but **Gioca** always executes result-only simulation. | In scope: team, formation, tactics, market, finance, stadium prices, training, standings/results, career save/load, and season progression. Out of scope: match controls, pitch rendering, live substitutions, watch mode, match-time joystick/audio. |
| DEV-004 | The original restored package asks the user to identify crests from a page-based copy-protection screen. | Android starts directly at the season selector; no copy-protection page, crest question, or code entry is shown. | The original prompt remains reference evidence only and cannot delay or block manager-mode access. |

DEV-001 means the Android target's "identical" behavior excludes the
interactive/watch match paths and their selector. The original selector and
`MANAGER.DAT` paths remain important reference evidence but are not required
user-facing features unless a later decision changes scope.

The primary Android product boundary is the complete manager main screen:

- manager identity and selected club (`Giocatore`, `Squadra`, crest);
- `ALLENATORE`: formation, tactics, opponent/avversari;
- `CLASSIFICA` and `RISULTATI`;
- `CALCIOMERCATO`: player purchase and sale;
- `FINANZE`: cash/ledger and decisions, including stadium ticket prices;
- `Menu principale`, `Memorizza`, `Carica/Esci`, and `Gioca`;
- every screen and dialog reachable from those controls.

The user-approved fidelity target for this in-scope manager experience is the
same functional behavior and the same type of visual experience: original
screen geometry, layout, palette/art direction, text hierarchy, controls,
dialogs, and navigation. This is not a modernized Compose/Material
reinterpretation. Android touch behavior may enlarge invisible hit regions or
add lifecycle conveniences, but must not intentionally redesign the visible
manager interface.

This is the authoritative feature scope. Original main-menu modes and
playable/watch match presentation are not included merely because the supplied
package also contains them.

## 4. Traceability model

Every requirement in `PC-CALCIO-3-phase0-requirements.csv` has:

- a stable requirement ID;
- a system area and feature/screen/input/data type;
- an evidence state (`verified`, `high-confidence`, `inferred`, `unknown`);
- a source file, disassembly area, or required capture;
- a source-code acceptance criterion;
- a dependency or evidence gap.

Evidence priority, from strongest to weakest:

1. byte-for-byte asset decoder plus deterministic fixture;
2. direct static control flow;
3. executable UI string or file reference;
4. calibrated original screenshot, recording, or input trace;
5. filename or historical convention.

The final per-file inventory remains
`docs\PC-CALCIO-3-phase1-inventory.csv`.

## 5. Feature inventory

### 5.1 Application and module flow

| ID | Feature | Current evidence | Phase 0 completion target |
|---|---|---|---|
| APP-01 | Launch and season dispatch | `CALCIO.EXE` selects several original modules; Android retains only manager-mode entry for the selected season. | Reproducible native season catalog and manager-state machine. |
| APP-02 | Copy-code protection | `ISTRUZIONI.txt` and 20 JPEG code pages. | Excluded under DEV-004; Android opens directly at the season selector. |
| APP-03 | Season landing screen | The original menu exposes several unrelated modes. | Android displays available seasons; initially only `1994/95` is enabled and enters Campionato Manager. |
| APP-04 | System/settings information | Information labels and effects settings exist. | Capture every setting, default, storage, and runtime effect. |
| APP-05 | Exit/abandon dialogs | Championship and match abandonment strings exist. | Enumerate confirmation order, result, and state preservation. |

### 5.2 Database and information

| ID | Feature | Current evidence | Phase 0 completion target |
|---|---|---|---|
| INF-01 | Team list and selection | Verified `SELEZIONA UNA SQUADRA`; 18 teams decoded. | Record all list sort, selection, disabled, and comparison behavior. |
| INF-02 | Player information | Player, squad, nationality, and current-club strings. | Define every field, source encoding, navigation, and editable destination type. |
| INF-03 | Referee information | `ARBITRI` and referee video strings. | Decode all records and capture pagination/details. |
| INF-04 | Coach/manager information | Coach information and `ALLENATORE` labels. | Define all fields and links to a team or formation. |
| INF-05 | Club information | President, stadium, trophies, and club fields. | Complete field catalogue and detail screens. |
| INF-06 | Team comparison | Explicit comparison and season-match statistics strings. | Define selectable teams, statistics, layout, and source season rules. |
| INF-07 | Historical competitions | `HISTORY.DAT` plus `CAMPIONI`, `COPPE`, and `UEFA` databases. | Capture all years, competitions, pages, tables, and filters. |

### 5.3 Competitions and calendar

| ID | Feature | Current evidence | Phase 0 completion target |
|---|---|---|---|
| CMP-01 | 1993-94 league information | Explicit season labels and standings/rank history. | Define imported historical season behavior separately from active 1994-95. |
| CMP-02 | 1994-95 championship | Main DBC naming and active championship strings. | Recover fixture generation, rounds, standings, points, qualification, and tie-breaks. |
| CMP-03 | Playoff/tiebreak | `Spareggio` and penalty-series messages. | Define the league-title playoff trigger, rules, presentation, and persistence. |
| CMP-04 | Coppa Italia | PCCALCIO club-palmarès label. | Historical/read-only honour count; no playable manager competition exists. |
| CMP-05 | Champions Cup | HISTORY, historical DBC, and palmarès label. | Historical information only; no active manager schedule or state. |
| CMP-06 | Cup Winners' Cup | HISTORY, historical DBC, and palmarès label. | Historical information only; no active manager schedule or state. |
| CMP-07 | UEFA Cup | HISTORY, historical DBC, and palmarès label. | Historical information only; no active manager schedule or state. |
| CMP-08 | Friendly match | Explicit menu label. | Define participants, result effects, injuries, and persistence behavior. |
| CMP-09 | Follow championship | Explicit menu label. | Determine automation, watched matches, and user control. |
| CMP-10 | New season | Explicit new-season string. | Recover promotions/relegations, carry-over data, resets, and generation. |

### 5.4 Career and team management

| ID | Feature | Current evidence | Phase 0 completion target |
|---|---|---|---|
| MGR-01 | Team selection | Verified manager selection screen. | Define all available teams, ownership role, and resulting initialization. |
| MGR-02 | Lineup | Formation and selected/unselected player lists. | Recover eligibility, 11-player constraints, bench, foreign-player limit, and goalkeeper rule. |
| MGR-03 | Tactics | Six named base tactics plus custom save/load. | Recover position geometry, behavior weights, validation, naming, overwrite, and persistence. |
| MGR-04 | Squad eligibility/bench | In-match substitute/expulsion messages plus manager lineup controls. | Recover bench eligibility and unavailable players; live in-match substitution UI is excluded by DEV-003. |
| MGR-05 | Training | `ALLENATOR`, coach, and training-injury strings. | Recover every training action, progression, fatigue, injury, and cost. |
| MGR-06 | Transfer market | Buy, sell, offers, acceptance, rejection, and one-purchase-per-round. | Recover valuation, windows, limits, contracts, AI offers, and failed-action behavior. |
| MGR-07 | Finance and stadium pricing | `FINANZE`, purchases, sales, stadium data, `aumento prezzo`, and `diminuzione prezzo`. | Recover editable ticket prices, limits, attendance/revenue formulas, ledger fields, and insolvency/termination rules. |
| MGR-08 | Injuries and suspensions | Explicit unavailable, injured, and suspended messages. | Recover duration, causes, healing, match eligibility, and display. |
| MGR-09 | Foreign-player restriction | Maximum three starting foreign players. | Verify whether restriction covers matchday squad, roster, transfer, and regional interpretation. |
| MGR-10 | Opponent simulation | `Turno del giocatore avversario` string. | Recover decisions and ordering for non-user teams. |
| MGR-11 | Save/load career | `ACTLIG`, `COMFILE`, save/load dialogs. | Generate and decode complete state; define versioning and corruption handling. |
| MGR-12 | News and market events | Dated market and injury messages. | Recover event feed order, persistence, presentation, and random triggers. |

### 5.5 Match setup and execution

| ID | Feature | Current evidence | Phase 0 completion target |
|---|---|---|---|
| MAT-01 | Match-type window | One 640x480 screen reconstructed. | Reference-only under DEV-001. The entire window is absent from Android; manager **Gioca** goes directly to result simulation. |
| MAT-02 | Play match | Static path launches `MANAGER.DAT`. | Excluded from Android user scope by DEV-001; retain only enough evidence to identify the result-only path. |
| MAT-03 | Watch match | Both control bits forced; `MANAGER.DAT` launched. | Excluded from Android user scope by DEV-001. |
| MAT-04 | Result-only match | No `MANAGER.DAT` launch; internal simulation. | Android target: invoke this directly from manager **Gioca** and recover random seed, results, events, injuries, and reports. |
| MAT-05 | Result simulation transition | Direct internal `PCMANAG` path. | Recover preconditions, deterministic random state, and post-match career updates without `MANAGER.DAT`. |
| MAT-06-MAT-14 | Playable/watch match mechanics | `MANAGER.DAT` and match animation/audio assets. | Excluded by DEV-003; retain only as original-package reference evidence. |
| MAT-15 | End-of-result report | Goals/results and `goles.dat` references. | Recover score, scorers, injuries/cards, finance/state effects, and return destination. |
| MAT-16 | Match audio | Eleven VOC files and playback indices partially mapped. | Excluded because direct result mode does not enter `MANAGER.DAT` or the VOC path. |

## 6. Screen inventory

The matrix below is the initial screen catalogue. Static labels prove that a
screen or dialog is likely implemented, but every row marked `capture required`
must be verified in the reference environment before becoming a visual
acceptance test.

| Screen ID | Screen or dialog | Entry point | Evidence state | Required capture |
|---|---|---|---|---|
| SCR-001 | Startup/package launch | `CALCIO.EXE` | Verified module, UI not fully captured | Startup, errors, scaling |
| SCR-002 | Code protection | Instructions/JPEGs | Inferred | Both prompts, valid/invalid responses |
| SCR-003 | Main menu | Module strings | High-confidence | All branches and selected states |
| SCR-004 | Championship mode selection | Follow/play/manage strings | High-confidence | Inputs, defaults, return state |
| SCR-005 | Team information hub | `PCCALCIO` strings | High-confidence | Navigation and disabled entries |
| SCR-006 | Team selection | `PCCALCIO`/`PCMANAG` | Verified | Full list, filters, scroll |
| SCR-007 | Player list | `TUTTI I GIOCATORI` | Verified label | Columns, sort, filters, details |
| SCR-008 | Player detail | Information strings | Verified label | Every field and status |
| SCR-009 | Referee list/detail | `ARBITRI` labels | High-confidence | Both videatas/pages |
| SCR-010 | Coach list/detail | `ALLENATORI` labels | High-confidence | Data fields and navigation |
| SCR-011 | Club/president/stadium/trophy | Club information strings | High-confidence | Tabs/detail variants |
| SCR-012 | Team comparison | Comparison strings | Verified label | Team pairs, seasons, metrics |
| SCR-013 | 1993-94 league standings | Standings strings | Verified label | All rounds and row states |
| SCR-014 | Round-by-round table | Position-by-round string | Verified label | Chart/table interaction |
| SCR-015 | Historical competition index | `HISTORY` strings | Verified | All competition branches |
| SCR-016 | Historical results | `HISTORY.DAT` databases | High-confidence | Year/page pagination |
| SCR-017 | Manager main screen | `PCMANAG` labels | High-confidence | Default, side panels, availability |
| SCR-018 | Standings | `CLASSIFICA` | Verified label | Active/user/canonical ordering |
| SCR-019 | Results | `RISULTATI` | Verified label | Rounds, events, drill-down |
| SCR-020 | Squad/formation | `FORMAZIONE` | Verified label | Drag/select/change behavior |
| SCR-021 | Tactics list | `TATTICHE` | Verified label | Base/custom/order |
| SCR-022 | Tactics editor | Base tactic strings | High-confidence | Every editable position/parameter |
| SCR-023 | Tactic load/save/overwrite | Explicit dialogs | Verified | File list, errors, overwrite |
| SCR-024 | Coach/training | `ALLENATORE` | Verified label | Actions and outcomes |
| SCR-025 | Transfer market hub | `CALCIOMERCATO` | Verified label | Categories, filters, actions |
| SCR-026 | Buy player | Explicit flow | Verified | Search, cost, confirm, errors |
| SCR-027 | Sell player | Explicit flow | Verified | Offer list, accept/reject/errors |
| SCR-028 | Finance | `FINANZE` | Verified label | All ledger rows and period |
| SCR-029 | News/event feed | Dated event strings | High-confidence | Ordering, type variants |
| SCR-030 | Match selector | Static reconstruction complete | Verified source, reference pending | All mode/auxiliary states |
| SCR-031 | Match preflight | Foreign-player/injury messages | Verified dialogs | Every blocking/warning path |
| SCR-032 | Match loading | Resource references | Inferred | Loading timing/assets |
| SCR-033 | Match field | `MANAGER.DAT` and EMP assets | High-confidence | Play/watch at all camera/timing states |
| SCR-034 | Pause menu | Match control logic | Inferred | Capture all pause branches |
| SCR-035 | Substitution | Explicit unavailable/selection labels | High-confidence | Selection limits and failures |
| SCR-036 | Injury event | Explicit injury dialogs | Verified label | Match/training variants |
| SCR-037 | Card/foul/referee event | Referee VOC/foul strings | High-confidence | All visible variants |
| SCR-038 | Half-time | Match timing resources | Inferred | State, options, statistics |
| SCR-039 | Full-time/result | `FINE DELLA PARTITA` | Verified label | Normal, abandoned, shootout |
| SCR-040 | Penalty/shootout/playoff | Playoff/penalty string | Verified label | Full sequence |
| SCR-041 | Match report/goals | `GOLES`/`GGOLES` | High-confidence | Scorers/events/persistence |
| SCR-042 | Save career | Explicit dialogs | Verified | Slots, success/errors, confirmation |
| SCR-043 | Load career | Explicit dialogs | Verified | Slots, success/errors, invalid data |
| SCR-044 | Abandon match/career | Explicit dialogs | Verified | Both confirm/cancel outcomes |
| SCR-045 | New season | Explicit string | Verified label | carry-over and reset confirmation |
| SCR-046 | Error/fatal dialogs | Module and runtime errors | Partially verified | All package/memory/file failures |

Any screen discovered during the reference-session capture must receive a new
`SCR` row before implementation begins.

## 7. Input inventory

| Input area | Original evidence | Android requirement | Phase 0 gap |
|---|---|---|---|
| Mouse/menu | `dosbox.conf` locks mouse; numerous selection controls | Touch is the primary Android interface; every menu control receives a directly usable touch target mapped to the original logical coordinates. | Capture mouse coordinates, hover, click/repeat, drag, and double-click behavior, then define larger touch hit areas without changing the visual layout. |
| Keyboard/menu | DOS-era selection and textual dialogs | Virtual controls plus optional physical keyboard. | Map every key by screen, Enter/Escape/letters/numeric paths. |
| Joystick/gamepad | DOSBox 2/4-axis joystick support is configured | Optional Android gamepad mapping with remappable controls; never required for menu or match operation. | Determine whether the original module reads joystick axes/buttons, but treat it as compatibility input rather than an Android dependency. |
| Played-match movement | Normal team-control mask exists | Primary touch movement control, using a virtual stick or D-pad, at original timing; the style remains user-selectable. | Recover direction quantization, diagonal priority, run/modifier behavior, then validate the touch layout through usability tests. |
| Played-match actions | Kick/tackle/catch/shoot resources exist | Primary semantic actions mapped to thumb-friendly on-screen buttons with optional configurable shortcuts. | Recover exact action conditions, press/hold/release semantics, repeat, and context switches. |
| Watched match | Both team-control bits forced | Touch controls can pause or navigate the camera only where the original permits. | Prove allowed inputs; do not add behavior under fidelity mode. |
| Tactical mouse operations | Formation and tactics screens | Drag/drop only if equivalent to the original interaction. | Capture selecting, swapping, dropping, cancellation, and invalid targets. |
| Save text/tactic name | Tactic naming strings | Android text entry with original character rules. | Recover allowed charset, max length, path, and duplicate behavior. |
| Back/home lifecycle | Not an original DOS concept | Must pause safely and preserve state; no desktop-module loss. | Define Android-specific lifecycle while keeping in-game behavior unchanged. |

Android input parity means parity of **game actions and outcomes**, not parity
of the physical original device. A touchscreen must be sufficient for every
menu, manager action, and playable match. A physical controller can be added as
an optional convenience, but it is not an installation, setup, or gameplay
requirement.

## 8. Data-file map

Every supplied file has a row in the phase-1 inventory with path, byte count,
hash, and current format identification. This table assigns that exhaustive
inventory to rewrite workstreams.

| File group | Exact covered files | Purpose/evidence | Editable replacement target |
|---|---|---|---|
| Dispatcher | `CALCIO.EXE` | Module dispatch and startup/errors | Android application state machine |
| Main overlay | `PCCALCIO.DAT` | Information, competitions, teams, players | UI and information-domain source |
| Career overlay | `PCMANAG.DAT` | Manager, formation, transfer, save/load, match setup | Manager source modules |
| Match overlay | `MANAGER.DAT` | Match rendering, animation, input, audio | Match-engine source modules |
| History overlay | `HISTORY.DAT` | Historical competition reader/UI | History source module |
| Utility/runtime | `LHA.EXE`, `dosbox.exe`, `SDL.dll`, `SDL_net.dll`, `CT-VOICE.DRV`, `FADRIVER.DRV` | Packaging/emulation/drivers, not game data | Excluded from APK; behavior documented or replaced natively |
| Main database | `CAL94951.DBC` | 1994-95 teams/players/rules data; team schema partly decoded | Versioned JSON/SQLite canonical database |
| Main crest database | `CAL94951.DGF` | 18 crest resources and possibly more data | PNG/WebP atlas plus source conversion manifest |
| Referee data | `ARBITRI.DBC`, `ARBITRI.DGF` | Referee table and support data | Canonical referee records |
| Competition data | `CAMPIONI.DBC`, `COPPE.DBC`, `UEFA.DBC` | Historical champions/cups/UEFA | Canonical historical competition records |
| Calendar/match data | `JORNAD1.DBC` | Round/fixture-related data; exact schema unknown | Calendar/fixture schema |
| Resource catalog | `PCFRES00.GRC` | GFX resource container/catalog hypothesis | Asset catalog |
| Static graphics | `GFX00.DAT` | 4-plane UI images and other graphics | Converted sprite/atlas assets |
| Palettes | `PAL1.BBM`, `PAL2.BBM`, `PAL3.BBM`, `PAL4.BBM`, `PAL5.BBM`, `PALLET.BBM`, `PALLET1.BBM` | 256-color palette/support resources | Palette and source-art conversion manifests |
| Pitch/background graphics | `BACKGR.EMF`, `BACKGR1.EMF` | Match backgrounds | Editable converted images/layers |
| Match maps | `MAP0.BIN`, `MAP1.BIN` | Rendering/control maps, exact schema unknown | Named map/collision data |
| Numbered EMP assets | `1.EMP` through `20.EMP` | Referenced match/animation subsystem | Named animation assets and frame tables |
| Named match/player EMP assets | All other 52 `.EMP` files listed in the inventory | Walk/run/stop/kick/fall/jump/ball/goal/referee actions | Named sprite sheets, animation timing, pivots, collision metadata |
| Equipment | `EQUIP\CAL1EQ00.DGF` through `CAL1EQ18.DGF` | 0-4 fixed 11,707-byte blocks per file | Team kit palettes/sprites and team mapping |
| Voice/audio | `V08*.VOC`, `V11*.VOC` (11 files) | Match commentary/event samples | Source PCM plus Android audio cues and trigger map |
| Configuration | `dosbox.conf`, `NOTAS\VHH.INI`, `TACTICS\VCHH.INI` | Emulator/package and tiny state/config files | Android settings and app-managed storage |
| Launch/protection material | `ISTRUZIONI.txt`, `CODICI\Pagina-4.JPG` through `Pagina-23.JPG` | Restored-package instructions and code pages | Build-time/legal/reference evidence; distribution decision required |
| Runtime-generated | `ACTLIG.DAT`, `COMFILE.DAT`, `GOLES.DAT`, `GGOLES.DAT`, `JORNAD%d.DBC` | Referenced, absent from supplied archive | Captured fixtures and versioned native save/state schemas |
| Missing referenced assets | `ATRAPA.EMP`, `CABEZA.EMP`, `CHILENA.EMP`, `PORTERIA.EMP`, `SATRAPA.EMP` | Referenced by `MANAGER.DAT`, absent from archive | Recover from a complete release or prove dead/obsolete paths |

## 9. Acceptance gates

### Gate A - Reference package

- Identify the exact original/restored release used as the authority.
- Record trusted media/package hashes, not only the supplied restored archive.
- Resolve missing code-page and match assets.
- Complete a controlled launch with copy-code handling documented.

### Gate B - Screen completeness

- Capture every reachable screen and modal at the original logical resolution.
- Assign every screen an `SCR` requirement.
- Record every transition, invalid input, loading state, and error path.

### Gate C - Asset completeness

- Decode every game resource used at runtime.
- Give every converted asset a source path, hash, dimensions, palette, timing,
  pivot, collision metadata, and final editable representation.
- Prove the five missing referenced EMP assets are present, replaceable, or
  unreachable in the selected build.

### Gate D - Data completeness

- Decode all DBC/DGF files required by active and historical modes.
- Produce referentially validated canonical tables.
- Capture and decode runtime `ACTLIG`, `COMFILE`, goal, and round files.
- Verify import/export against controlled original sessions.

### Gate E - Behavioral completeness

- Derive deterministic scenarios for every in-scope rule family.
- Test manager decisions, competition boundaries, result-simulation events,
  report generation, audio triggers, and error paths against the reference.
  Interactive/watch match behavior is reference-only under DEV-001.
- Record random state and timing sufficiently to reproduce outcomes.

### Gate F - Android release

- Run all source, lint, unit, golden, asset, integration, and device tests.
- Produce a signed release APK through a clean reproducible build.
- Install and operate the APK without any DOS or emulator dependency.
- Publish a compatibility report stating exact, approximated, and unresolved
  areas; release cannot claim full identity with unresolved core behavior.

## 10. Master implementation sequence

1. **Phase 0 - specification:** finish this catalogue, reference captures,
   rights decision, and acceptance baselines.
2. **Phase 1 - repository foundation:** initialize committed history/branches,
   Android project, CI, tests, asset policy, and architecture.
3. **Phase 2 - importer workbench:** decode formats into versioned editable
   data/assets with source hashes.
4. **Phase 3 - native shell:** season landing screen, logical 640x480
   rendering, scaling, touch input, manager navigation, localization,
   settings, and lifecycle.
5. **Phase 4 - information/history:** databases, lists, detail screens,
   comparisons, standings, and historical competitions.
6. **Phase 5 - career engine:** calendar, formation, tactics, finance,
   transfers, training, injuries, AI, saves, and season progression.
7. **Phase 6 - direct match result flow:** bypass the selector, apply
   preflight validation, invoke result-only simulation, and update match
   reports and post-match career state.
8. **Phase 7 - result simulation:** result-only league event simulation,
   goals, cards, injuries, reports, random state, and career side effects.
9. **Phase 8 - visual/audio fidelity:** all in-scope manager screens,
   result/report screens, palettes, fonts, hit regions, state art, and event
   sounds. Playable/watch match presentation is excluded by DEV-001.
10. **Phase 9 - differential validation:** screenshots, traces, save fixtures,
    deterministic manager and match scenarios, device QA.
11. **Phase 10 - release:** signed APK, source package, build reproduction,
    migration/rights notes, and compatibility report.

## 11. Repository and delivery workflow

The repository is `C:\Sviluppo\PAMA\PC-CALCIO`. It is a Git repository on
`master`, currently with no commits and no configured remote.

| Responsibility | Location | Owner/action |
|---|---|---|
| Research and implementation work | Local phase branch, initially `phase-0/specification` and later `feature/full-native-rewrite` | Assistant edits and commits locally when explicitly authorized |
| Push | Remote branch in the eventual configured remote | User pushes approved local commits |
| Merge request | Remote target branch, likely `main` or `master` after agreement | User opens the MR |
| Release | CI artifact or local reproducible build from the merged tagged commit | Assistant builds; user authorizes/signs external release |

No push destination or MR link can be supplied until a remote is configured.

## 12. Immediate Phase 0 work packages

1. Run a legal/rights inventory to decide what original material may ship.
2. Establish an authoritative original/restored package and its hashes.
3. Configure the original reference environment only for observation and
   screenshot/input capture.
4. Walk every menu and complete all reachable screenshots and transitions.
5. Record deterministic manager and match scenarios.
6. Resolve every `unknown` and `inferred` requirement or promote it to an
   explicit limitation.
7. Close Gate A-D before Android implementation begins.

## 13. Gate A status

Gate A is **blocked**. The supplied archive is reproducible and accepted as a
local research snapshot, but it is not accepted as the authoritative fidelity
baseline. The release cannot be independently authenticated, the bundled
DOSBox profile targets PC Calcio 4, and five hard-coded `MANAGER.DAT` asset
entries are absent.

The complete decision, evidence, hashes, missing-resource classification, and
remediation checklist are in
`docs\PC-CALCIO-3-phase0-gate-a-report.md`, with machine-readable gate results
in `docs\PC-CALCIO-3-phase0-gate-a-checks.csv`.

The first manager-scope visual capture pass is recorded in
`docs\PC-CALCIO-3-phase0-manager-capture-first-pass.md`, with the 27-item
branch matrix in `docs\PC-CALCIO-3-manager-capture-matrix.csv`. It includes
native 640x480 primary screens for all visible manager-hub branches; mutation,
edge-case, and subdialog passes remain open.

The current proof-of-coverage table is
`docs\PC-CALCIO-3-manager-recovery-status.md`, backed by
`docs\PC-CALCIO-3-manager-recovery-coverage.csv`. It explicitly distinguishes
proven data/control flow, partial behavior, unknown formulas, and excluded
playable-match systems. The state-format contract is documented in
`docs\PC-CALCIO-3-actlig-state-format.md`.
