# PC Calcio 3 - Phase 1 technical report

## Scope

This report is based on the archive actually supplied by the user:

`C:\Users\manuele.paolantonio\Downloads\PC CALCIO 3.rar`

| Property | Verified value |
|---|---:|
| Archive format | RAR |
| Archive size | 3,593,735 bytes |
| SHA-256 | `17222E57E47C8507B9768AAEE937A2B450A372F86225494188AB236E4A7EAE50` |
| Files in archive | 158 |
| Expanded file bytes | 8,768,025 |
| Root directory | `CALCIO3` |

The full path, byte count, SHA-256, and a format classification for every file are recorded in `docs\PC-CALCIO-3-phase1-inventory.csv`. The archive was extracted only into `.analysis\original` for local analysis. That directory is ignored by Git.

Confidence terms used below:

- **Verified**: directly established from headers, bytes, names, strings, sizes, or structural relationships.
- **Hypothesis**: technically plausible, but not yet proven by a decoder or execution trace.
- **Unknown**: no sufficient evidence in the supplied package.

This is a technical assessment, not a legal opinion. Local technical analysis is not the same as redistributing original assets. Any later incorporation or redistribution of original artwork, audio, text, names, databases, or executable material requires a separate rights review.

## 1. Executive findings

1. **No source code is present.** The package contains DOS/Windows binaries, data, graphics, audio, and support files, but no `.c`, `.cpp`, `.h`, `.asm`, `.pas`, project, build, debug-symbol, or source-map files.
2. **The main game is a DOS 16-bit binary suite.** `CALCIO.EXE` is an 18,542-byte MZ executable that references separate MZ modules named `PCCALCIO.DAT`, `PCMANAG.DAT`, `MANAGER.DAT`, and `HISTORY.DAT`.
3. **The main database candidate is present.** `CAL94951.DBC` is 826,603 bytes and is paired with `CAL94951.DGF`; its naming and embedded 1994-95 strings strongly suggest the original season database, but its schema is not decoded.
4. **Original visual/audio resources appear to be present.** Audio is in standard Creative Voice (`.VOC`) containers. Most graphics are in proprietary `.EMP`, `.EMF`, `.DGF`, `.GRC`, `.DAT`, and `.BIN` containers and are not yet directly renderable.
5. **The package is not pristine and is not self-validating.** `ISTRUZIONI.txt` calls it a version "restaurata" by a third party. The bundled `dosbox.conf` points to `C:\Calcio4` and `calcio4.exe`, not `C:\CALCIO3` and `CALCIO.EXE`.
6. **A faithful Android rewrite is technically possible, but exact fidelity is not currently demonstrable.** The package contains enough material to start a format and behavioral reverse-engineering campaign. It does not yet provide enough decoded information to claim a complete copy of the UI, database, rules, or match engine.
7. **The largest risk is not Android export.** It is recovering undocumented binary formats and proving that recovered behavior matches the original deterministically.

## 2. Verified inventory

| Extension/type | Files | Bytes | Current assessment |
|---|---:|---:|---|
| `.EMP` | 72 | 379,072 | Custom indexed/sprite-like containers |
| `.DGF` | 21 | 950,768 | Custom database/graphics data, including equipment |
| `.JPG` | 20 | 710,842 | Instruction/copy-protection page scans |
| `.VOC` | 11 | 136,890 | Standard Creative Voice audio |
| `.BBM` | 7 | 8,236 | IFF FORM/PBM files, each with a 256-color CMAP |
| `.DBC` | 6 | 844,294 | Custom database/binary data |
| `.DAT` | 5 | 1,233,685 | Four DOS MZ modules and one graphics container |
| `.EXE` | 3 | 3,813,465 | DOS game/utility plus Windows DOSBox executable |
| `.BIN` | 2 | 30,720 | Custom binary map/data files |
| `.dll` | 2 | 461,543 | Windows SDL runtime libraries |
| `.DRV` | 2 | 46,573 | DOS MZ or Sound Blaster/device driver modules |
| `.EMF` | 2 | 127,984 | Large custom graphics containers |
| `.INI` | 2 | 9 | Tiny persistent settings (`si`, `set`) |
| `.conf` | 1 | 10,185 | DOSBox 0.73 configuration, apparently stale/mismatched |
| `.GRC` | 1 | 12,771 | Custom GFX resource container/catalog |
| `.txt` | 1 | 988 | Italian package/launch instructions |

The archive has four functional subdirectories:

- `EQUIP`: 19 `CAL1EQxx.DGF` equipment/kit resource files.
- `CODICI`: 20 JPEG pages named `Pagina-4.JPG` through `Pagina-23.JPG`.
- `NOTAS`: `VHH.INI`.
- `TACTICS`: `VCHH.INI`.

`Pagina-1.JPG`, `Pagina-2.JPG`, and `Pagina-3.JPG` are not present. That is a verified package gap, but their importance to the game cannot be established from the inventory alone.

## 3. Executable and module layout

### Verified DOS MZ modules

| File | Bytes | Header | Relocations | Purpose evidence |
|---|---:|---:|---:|---|
| `CALCIO.EXE` | 18,542 | 1,024 | 40 | Main launcher; contains `"PC CALCIO v1.0 Campionato 94-95"` |
| `PCCALCIO.DAT` | 174,162 | 11,776 | 2,583 | Main game, information screens, competitions, data access |
| `PCMANAG.DAT` | 233,644 | 15,872 | 3,521 | Career/manager operations and persistence |
| `MANAGER.DAT` | 83,842 | 2,560 | 321 | Match/animation resources, drivers, and rendering-related code |
| `HISTORY.DAT` | 105,746 | 5,632 | 1,123 | Historical competition displays/data |
| `LHA.EXE` | 34,283 | 512 | 4 | DOS archiver utility, not a game module |

`CALCIO.EXE` references all four main `.DAT` modules by filename. It also emits explicit Spanish error messages for failure to execute the database, game, manager, or history components. This strongly supports a dispatcher/overlay design rather than a single monolithic executable.

Borland runtime strings are embedded in the modules:

- `Borland C++ - Copyright 1991 Borland Intl.`
- DOS and floating-point error messages.
- Italian user-interface strings mixed with Spanish file/error strings.

### Verified Windows support binaries

`dosbox.exe` is a Windows 32-bit PE executable (`0x14c`, x86) with an embedded MZ stub and nine PE sections. `SDL.dll` and `SDL_net.dll` are Windows runtime libraries. They belong to the bundled Windows DOSBox wrapper, not to the original DOS game logic.

No emulator binary should be part of the final Android application. DOSBox can still be considered only as a development-time behavioral oracle if the original environment is later used to capture screens, inputs, timing, and results. That is separate from shipping an emulator.

## 4. File formats and recoverability

### Directly identifiable standard formats

#### Creative Voice audio - `.VOC`

- **Verified**: 11 files have a valid `Creative Voice File` header.
- **Verified**: declared VOC version is 1.10 and standard uncompressed sample blocks are present.
- **Verified sample rates**: the 1994-era `V08...` blocks use approximately 8,000 Hz; several `V11...` files use approximately 11,111 Hz or 13,158 Hz.
- **Recovery assessment**: high. A converter can parse and transcode these files with an ordinary VOC parser. Contents still require a later usage/rights classification before inclusion in a distributable artifact.

#### IFF/PBM palettes - `.BBM`

- **Verified**: all seven files are IFF `FORM`/`PBM` and include `BMHD`, `CMAP`, `GRAB`, and `CRNG` chunks.
- **Verified**: each contains a 256-entry, 8-bit color map.
- **Verified dimensions**: 5x5, 5x7, 6x6, or 9x7 pixels in the metadata.
- **Assessment**: these are directly parseable palette/support files; the small declared image dimensions suggest that the actual game screens are not stored directly in these files.

#### JPEG pages

- **Verified**: 20 ordinary JPEG files, approximately 745-880 pixels wide and 139-190 pixels high.
- **Verified role from package context**: accompanying copy-code/instruction scans, not demonstrated in-game assets.
- **Recovery assessment**: direct.

#### Text/configuration

- `ISTRUZIONI.txt`: Italian launch instructions and package provenance claim.
- `NOTAS\VHH.INI`: contains `si`.
- `TACTICS\VCHH.INI`: contains `set`.
- `dosbox.conf`: standard DOSBox 0.73-style INI, but points to the wrong game path/name.

### Custom formats

#### `EMP` and `EMF`

- **Verified**: all 72 `EMP` files and both `EMF` files have a custom 16-byte header/alignment layout.
- **Verified**: for every file, the unsigned 16-bit value at byte offset 8 equals `file_size / 16`.
- **Verified**: the first three 16-bit values vary systematically. Names such as `WALK`, `RUN`, `KICK`, `FALL`, `BALL`, `SHADOW`, `IN`, and `OUT` indicate animation/action-related resources.
- **Hypothesis**: the first two values encode sprite dimensions, frame count, or grid dimensions, and later words describe RLE/packed frame offsets.
- **Unknown**: exact field semantics, palette selection, frame timing, transparency, packing, and per-frame geometry.
- **Recovery assessment**: moderate-to-high effort. A decoder should be validated with visual output, not only header parsing.

#### `DGF`

- **Verified**: all 19 `EQUIP` files begin with the 36-byte string `Copyright (c)1994 Dinamic Multimedia`.
- **Verified**: after a 4-byte metadata header, non-empty equipment files consist of exactly zero to four blocks of 11,707 bytes.
- **Verified metadata pattern**: files contain 4, 3, 2, 1, or 0 complete blocks. The 0-block files total exactly 40 bytes and duplicate each other.
- **Hypothesis**: each 11,707-byte block is a kit/club graphics entry. The one-to-four count likely represents teams or variants rather than arbitrary padding.
- **Unknown**: image dimensions, bit depth, palette indices, compression, and record naming.
- **Recovery assessment**: high probability of successful recovery after disassembling the reader or using known input/output captures.

`CAL94951.DGF` is now partially decoded for the season's crest resources.
The 32-bit references in `CAL94951.DBC` point to DGF records containing:

1. a big-endian 16-color count;
2. 16 RGB triples;
3. a 9-byte 4-plane GFX header; and
4. row-interleaved, MSB-first pixel data.

The 18 team crests are 48 pixels wide; 17 are 64 pixels high and Lazio is
65. `ARBITRI.DGF` still has no decoded schema.

#### `DBC`

- **Verified**: `ARBITRI.DBC`, `CAMPIONI.DBC`, `COPPE.DBC`, and `UEFA.DBC` have a 68-byte copyright/text banner ending in `0A 1A`.
- **Verified**: `CAL94951.DBC` has a different 36-byte Dinamic banner and binary payload.
- **Verified integer relationships**:
  - `ARBITRI.DBC`: 3,087 payload bytes = 49 x 63.
  - `CAMPIONI.DBC`: 7,791 payload bytes = 49 x 159.
  - `COPPE.DBC`: 2,456 payload bytes = 8 x 307.
  - `UEFA.DBC`: 2,826 payload bytes = 18 x 157.
- **Hypothesis**: these files contain fixed records, and the arithmetic may expose record counts or records plus metadata. The factorization alone does not prove their schema.
- **Verified limitation**: player/team/referee names and numeric fields do not appear as ordinary plaintext after the header.
- **Verified**: `CAL94951.DBC` starts with the 36-byte Dinamic banner, version marker `300`, and team count `18`.
- **Verified**: team names use length-prefixed byte strings XOR-obfuscated by `(index + length + 0xC0) & 0xFF`.
- **Verified**: after the full, short, and file-name strings, each team record stores a 32-bit `CAL94951.DGF` crest offset.
- **Verified runtime binding**: `PCMANAG.DAT` copies the 32-bit reference into `DS:0x9ABA + team_id*16` through the DGF resource loader, and the selector draws slots at `(16,61)` and `(574,61)`.
- **Unknown**: the remaining player, tactics, finance, and historical fields.
- **Recovery assessment**: the team-ID/name/crest mapping is complete; full player and season-schema recovery remains moderate-to-high effort.

#### `GFX00.DAT` and `PCFRES00.GRC`

- **Verified**: `GFX00.DAT` is not an MZ executable; it begins with binary/resource data.
- **Verified**: `PCFRES00.GRC` begins with `GFX Resource file` and Dinamic Multimedia credit strings.
- **Hypothesis**: `.GRC` is a resource directory/index and `GFX00.DAT` is the associated packed resource data.
- **Unknown**: entry table, offsets, compression, and pixel encoding.
- **Recovery assessment**: likely recoverable through static analysis of the resource reader in `PCCALCIO.DAT`/`PCMANAG.DAT`.

#### `MAP0.BIN` and `MAP1.BIN`

- **Verified**: each is 15,360 bytes.
- **Hypothesis**: these are rendering/control maps used by the match animation subsystem.
- **Unknown**: dimensions and field representation.

## 5. Data and gameplay evidence

The binary modules contain direct UI labels and error strings. These are evidence of implemented areas, not proof of every hidden rule:

### Management

- `SELEZIONA UNA SQUADRA`
- `FORMAZIONE`
- `ALLENATORE`
- `CALCIOMERCATO`
- `FINANZE`
- player purchase/sale/offer/acceptance/rejection messages
- injury and unavailable-player handling
- foreign-player limits
- saving and loading a championship

### Competitions and information

- league, standings, round-by-round standings, and results
- Coppa Italia as a club-palmarès honour statistic
- European Champions Cup as historical information
- Cup Winners' Cup as historical information
- UEFA Cup as historical information
- 1993-94 and 1994-95 references
- team, coach, player, referee, stadium, trophy, and society information
- historical European competitions from 1955-1994

### Match simulation resources

The `MANAGER.DAT` module references animations or resources for walking, running, stopping, jumping, kicking, falling, shooting, ball control, goals, celebrations, shadows, tackles, and referee/game sounds. The 20 numbered `EMP` files and the named action `EMP` files therefore appear to belong to an animation/rendering subsystem.

This establishes a league manager plus historical-information screens. The cup
labels belong to palmarès/history data: `PCMANAG.DAT` has no cup labels or state
readers, and `ACTLIG.DAT` contains only the league schedule plus a reserved
playoff slot.

## 6. Source-code status

No original source files are present.

Expected module relationships can still be inferred from code strings:

- `CALCIO.EXE` -> dispatcher for database, history, game, and manager modules.
- `PCCALCIO.DAT` -> championship/database views, teams, players, referees, coaches, history access.
- `PCMANAG.DAT` -> career/manager UI and rules, transfers, finances, formations, saves.
- `MANAGER.DAT` -> match/action rendering and audio driver/resource loading.
- `HISTORY.DAT` -> historical competition displays and data readers.

This is binary reverse engineering, not source recovery.

## 7. Package gaps and inconsistencies

### Likely runtime-generated files

The modules reference files that are absent from the archive:

- `ACTLIG.DAT`
- `COMFILE.DAT`
- `GOLES.DAT`
- `GGOLES.DAT`
- `JORNAD%d.DBC` patterns

These may be saved-career, control, scoreboard, or generated runtime files. Their absence cannot be treated as package corruption until a launch trace is performed.

### Static resource references absent from the package

`MANAGER.DAT` references `ATRAPA.EMP`, `CABEZA.EMP`, `CHILENA.EMP`, `PORTERIA.EMP`, and `SATRAPA.EMP`, which are not present.

Possible explanations include an obsolete code path, modules compiled for a slightly different release, resource aliases, generated files, or an incomplete restored package. Current evidence does not distinguish them.

### DOSBox mismatch

The shipped `dosbox.conf` auto-exec section contains:

```text
MOUNT C C:\Calcio4
C:
calcio4.exe
```

The package instructions instead say to drag `CALCIO.EXE` onto DOSBox. The configuration therefore cannot be used as authoritative evidence for the packaged game's correct launch setup.

### Provenance/integrity limitations

- The instructions call this a restored third-party package.
- No original media manifest or trusted checksums were supplied.
- The archive may combine files from patches or different releases.
- A clean install/reference run has not been performed yet.

## 8. Reverse-engineering difficulties

| Difficulty | Current impact |
|---|---|
| Undocumented custom `EMP`/`EMF`/`DGF`/`DBC`/`GRC` formats | Resource and database decoding cannot use stock libraries |
| 16-bit DOS code and relocations | Requires a DOS-aware disassembler/debugger and segmented-memory modeling |
| No symbols, source, or debug build | Function/field names must be inferred from callers and behavior |
| Main season text is not plaintext | Database extraction must identify encoding/packing and records |
| Four cooperating code modules | State transitions cross executable boundaries |
| Potentially altered/restored package | Some missing references may be real defects or stale code paths |
| Indexed/planar-era graphics | Palette, RLE, transparency, and animation timing must be reconstructed |
| Hardware-era behavior | Timing, keyboard/mouse state, sound, and screen modes may affect observations |
| No behavioral specification | Exact rules require black-box experiments and differential tests |
| Hidden arithmetic/AI | Functional equivalence of match and transfer algorithms cannot be proven by UI alone |

No evidence of active anti-debugging, polymorphism, modern executable packing, or strong encryption was established in this first pass. Their absence is not proven; targeted disassembly is still required.

## 9. Feasibility assessment

### Technically recoverable now

- Archive manifest and file integrity.
- JPEG documentation/code scans.
- Standard Creative Voice audio.
- IFF palette/color data.
- Embedded UI strings and referenced filenames.
- DOS MZ module boundaries and resource dependency graph.
- Basic custom container regularities.

### Recoverable with a focused reverse-engineering phase

- EMP/EMF sprite dimensions, offsets, animation timing, and pixels.
- DGF equipment records.
- GRC/GFX resource index and images.
- Main database records and schema.
- Save-file schema after runtime generation.
- Screen states, dimensions, hit regions, and navigation.
- Most visible manager/competition rules.

### Not currently guaranteed

- Exact match-simulation algorithm.
- Exact AI/valuation/transfer formulas.
- Hidden random-number generator and deterministic seed behavior.
- Complete error/edge-case behavior.
- Complete package integrity and original release identity.
- Pixel-identical rendering on Android without a calibrated original screen capture set.
- Use of original assets in a distributable build, which remains a separate rights question.

**Conclusion:** a native Android reimplementation can be architected now, but a claim of complete or exact fidelity is premature. The immediate blocker is specification extraction, not Android technology.

## 10. Recommended technology

### Recommended application stack

- **Godot 4**
  - Strong 2D/custom-canvas rendering without Android widget styling.
  - Fixed logical resolution, integer/nearest-neighbor scaling, and letterboxing are straightforward.
  - Direct touch input and landscape-only Android export.
  - Offline by default.
- **GDScript** for application flow, UI state, rule orchestration, and most manager logic.
- **C++ GDExtension only where justified** for binary importers or a measured performance hotspot. It should not be introduced pre-emptively.
- **SQLite** for normalized football data and versioned persistent career state, preferably behind a repository interface and a pinned Godot SQLite extension.
- **JSON** for non-transactional rule/configuration tables.
- **Godot SceneTree/custom `Control` equivalents only as logical navigation infrastructure**, not Material Design components. Rendering and hit regions should use the original fixed-coordinate layout.

### Why Godot is preferable to a native Android-only rewrite

Godot provides a direct custom 2D renderer, input-coordinate transforms, testable game logic, rapid desktop reference tooling, and Android export from one codebase. A Kotlin/Compose application would be easier to integrate with native Android services, but would require more effort to reproduce a DOS-era pixel UI precisely and would make desktop behavioral tooling less convenient.

### Architecture boundary

The initial architecture should have independent modules:

1. `ui/`: original-style screen renderers and navigation state.
2. `manager/`: squad, finance, transfer, staff, and season orchestration.
3. `match/`: deterministic match simulation and rating algorithms.
4. `competitions/`: league/cup rules, fixtures, standings, qualification.
5. `football_data/`: teams, players, seasons, contracts, and competition definitions.
6. `saves/`: versioned snapshot/migration layer.
7. `resources/`: decoded internal resource formats and palettes.
8. `tools/importers/`: development-time readers for source formats; not included in a shipping emulator.
9. `tests/`: unit, property, golden-output, save migration, and visual regression tests.

The football database and competition-rule records must not depend on a specific season. A season is a versioned data pack containing teams, memberships, squads, competitions, schedules/rules, and initial values. The career state must store the data-pack ID and schema version.

## 11. Concrete start-up strategy

### Step 1 - Reproducible research manifest

Build a small Python/command-line research utility, not game UI, which:

- verifies the archive hash;
- lists every member with size and SHA-256;
- recognizes MZ/PE, VOC, IFF/CMAP, and the discovered EMP/EMF/DGF container invariants;
- emits JSON and CSV reports;
- never copies resources into distributable application assets automatically.

The current inventory CSV is the first expected output shape.

### Step 2 - Format decoders with visual/data assertions

Implement one decoder at a time:

1. VOC -> WAV/PCM and sample metadata.
2. BBM -> parsed palette table.
3. DGF equipment -> block index, metadata, and candidate pixels.
4. EMP/EMF -> raw frame decoding.
5. GRC/GFX -> resource entry extraction.
6. DBC -> typed records, only after field boundaries are evidenced.

Each decoder needs fixtures, checksums, parser bounds checks, and a human-inspectable debug export.

### Step 3 - Original behavior capture

Use the original DOS environment only as a development-time reference, if it can be launched safely:

- capture every screen and modal;
- record exact logical resolution, palette, font, frame timing, input targets, and navigation transitions;
- create scripted scenarios for saves, standings, transfers, injuries, finance, cups, and match outcomes;
- compare repeated scenarios to detect deterministic/random behavior.

No emulation code or original executable should enter the final Android runtime.

### Step 4 - Functional specification and test corpus

Turn observations into:

- screen catalog and navigation graph;
- event/rule specifications;
- data dictionary;
- known fixture matches with input and expected output;
- save snapshots and invariants;
- unanswered-research backlog.

### Step 5 - First production implementation

The first implementable Android slice should be a single measured, verified screen:

- fixed logical canvas;
- exact aspect ratio and letterbox;
- touch-to-canvas coordinate conversion;
- deterministic state transitions to one next screen;
- decoded palette and font assets only after their usage and rights are classified;
- no invented manager behavior.

This is the earliest vertical slice that can prove rendering, touch, scaling, and navigation without pretending to be a complete game.

## 12. Information still required

Before a fidelity-complete implementation can be estimated credibly, the following evidence is still needed:

1. Whether the package launches in the original reference environment and whether startup requires manual files/codes.
2. A trustworthy original release/media identity or checksums to validate this restored package.
3. The actual logical screen resolution and graphics mode used by each major module.
4. Screen captures for every reachable UI state and modal.
5. Source-format decoders for the remaining EMP/EMF/GRC/GFX/BIN/DBC fields.
6. Generated save files (`ACTLIG`, `COMFILE`, goals/tactics files) after controlled runs.
7. Test scenarios for match results, player evolution, injuries, transfers, finance, competition progression, and season boundaries.
8. Random-seed/timing behavior needed to reproduce deterministic outcomes.
9. Clarification of which original copyrighted resources, if any, may be shipped and under what authorization.
10. A decision on the fidelity target for cases where the original package is incomplete or behaves inconsistently.

## 13. Recommended first implementation

The implemented reproducible **research manifest and format-probe CLI** is `tools\research_manifest.py`. It verifies the known archive hash, inventories members without executing them, recognizes MZ, PE, VOC, BBM, EMP, EMF, and DGF structures, and writes deterministic JSON and CSV reports.

The static match-mode/audio trace is documented separately in
`docs\PC-CALCIO-3-audio-mode-analysis.md`.

That trace also establishes that the mode captions are not plaintext in
`GFX00.DAT` or `PCFRES00.GRC`: control IDs `0x64`, `0x65`, and `0x66`
map to play/watch/result-only behavior, but their exact rendered Italian
wording remains pending a graphics decoder or captured-screen evidence.

Run it from the repository root:

```powershell
python tools\research_manifest.py "C:\Users\manuele.paolantonio\Downloads\PC CALCIO 3.rar" `
  --json-out research-manifest.json `
  --csv-out research-manifest.csv
```

The known supplied archive SHA-256 is the default expected value. A failure to match that value stops before member inspection or report generation.

To additionally decode verified codec-0 Creative Voice PCM blocks into
lossless 8-bit mono WAV debug files, supply an explicit output directory:

```powershell
python tools\research_manifest.py "C:\Users\manuele.paolantonio\Downloads\PC CALCIO 3.rar" `
  --json-out research-manifest.json `
  --csv-out research-manifest.csv `
  --decode-voc-dir ".analysis\decoded-voc"
```

VOC samples are copied without conversion. Every physical codec-0 PCM block
is retained in file order. Repeat/control blocks remain in the manifest
metadata but are not expanded, because the control semantics still need to
be verified from the original reader; unsupported codecs, invalid headers,
and truncated blocks abort conversion before any WAV is written. The WAV
outputs are debug artifacts and are not application assets.

To render the statically identified PCMANAG match-control payloads as
nearest-neighbor 1-bit debug PNGs, use:

```powershell
python tools\research_manifest.py "C:\Users\manuele.paolantonio\Downloads\PC CALCIO 3.rar" `
  --json-out research-manifest.json `
  --csv-out research-manifest.csv `
  --decode-gfx-controls-dir ".analysis\decoded-gfx-controls"
```

The decoder verifies the actual match-selector stream and control table:
`PCMANAG.DAT:0x30C80` contains nine GRC-format drawing commands plus a
terminator, and `PCMANAG.DAT:0x30CF8` contains five 24-byte control records.
The GFX offsets are 32-bit low/high pairs. Each resolves to a
9-byte resource header followed by row-interleaved 4-plane pixels (MSB first).
The tool renders that data with the first 16 colors from `PAL1.BBM`, applies
the GRC line/fill/outline commands, and emits:

- `match-mode-panel-selected-0.png`;
- `match-mode-panel-selected-1.png`;
- `match-mode-panel-selected-2.png`;
- `match-mode-panel-structure.png`, an alias of selected mode 0;
- `match-mode-panel.json`, with all source records and hashes.

The result contains the decoded pitch, watch/stadium, scoreboard, and
auxiliary artwork. The mode controls do not contain separate literal text
labels; their captions are pictorial. The visible `0-2` in the result control
is part of the decoded scoreboard image.

To render the current-match text layer, supply the missing runtime values:

```powershell
python tools\research_manifest.py "C:\Users\manuele.paolantonio\Downloads\PC CALCIO 3.rar" `
  --decode-gfx-controls-dir ".analysis\decoded-fullscreen" `
  --home-team-id 0 `
  --away-team-id 1 `
  --playoff
```

The IDs resolve the short names and crests directly from `CAL94951.DBC` and
`CAL94951.DGF`: `0 Milan`, `1 Juventus`, `2 Sampdoria`, `3 Lazio`,
`4 Parma`, `5 Napoli`, `6 Roma`, `7 Torino`, `8 Foggia`, `9 Cremonese`,
`10 Genoa`, `11 Cagliari`, `12 Inter`, `13 Reggiana`, `14 Fiorentina`,
`15 Bari`, `16 Brescia`, and `17 Padova`.

If IDs are omitted, visible text placeholders are still used and no crest is
rendered. `--home-team` and `--away-team` remain available as explicit text
overrides. The original embedded font at `PCMANAG.DAT:0x36A08` is used, with
the original 4-pixel space fallback. No `ACTLIG.DAT` or career state is
present, so the actual current fixture/home-away selection is still not
inferable; the IDs only reconstruct an explicitly requested fixture.
`match-mode-panel.json` records the DBC/DGF offsets, palette/resource geometry,
draw coordinates, and provenance.

It does not begin a blind UI or gameplay rewrite, and it gives the subsequent decoder work stable fixtures.
