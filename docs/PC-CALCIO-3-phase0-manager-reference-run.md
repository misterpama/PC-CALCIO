# PC Calcio 3 - minimal manager-profile reference run

## 1. Scope

This run continued the isolated Phase 0 reference session from the already
verified `PCCALCIO -> PCMANAG` handoff. The objective was to:

- create one minimal human manager;
- select one club;
- capture the championship-save interaction;
- enter the match flow;
- capture `ACTLIG.DAT` generation;
- document every reached screen and module transition;
- preserve the original package unchanged.

The run used the local mutable copy at:

`C:\Sviluppo\PAMA\PC-CALCIO\.analysis\reference-run-pc-calcio-3\game`

The 158-member original extracted package remained untouched and continued to
match its recorded inventory.

## 2. Minimal scenario

| Scenario field | Value |
|---|---|
| User/manager name | `TEST` |
| Human player slots used | 1 |
| Selected club | Milan |
| Manager mode | Campionato Allenatore |
| Save archive | `0` |
| First fixture | Milan - Genoa |
| Reference match-presentation intent | Interactive/play path, observed only to capture the module handoff |

No second human player was created. **Continua** was used to leave
`GIOCATORE 2` empty.

## 3. Screen and transition sequence

| Step | Screen or transition | Observation |
|---:|---|---|
| 1 | PCMANAG profile entry | `INTRODUCI IL TUO NOME`, 18 crest/team positions, empty player list. |
| 2 | Player row created | Name `TEST` accepted; screen advanced to team selection for player 1. |
| 3 | Milan selected | Milan crest selected, row 1 showed `TEST` and `Milan`; the UI advanced to player 2. |
| 4 | Continue without player 2 | **Continua** was activated, leaving player slot 2 blank. |
| 5 | Allenatore main screen | Header showed tournament/day `GIORNATA 1`, user `TEST`, and Milan; available panels were Formation, Tactics, Data/News, and Results. |
| 6 | Save action | **Memorizza** opened the championship archive dialog. |
| 7 | Archive selection | The user selected archive `0` and activated **Memorizza** in the archive mask. |
| 8 | Save confirmation | A final **Si/No** confirmation mask opened; **Si** was confirmed by the user. |
| 9 | Saved archive | `TACTICS\LIGA.0` was created. The save-mask list remained open with the saved entry. |
| 10 | Return to manager | The save mask was closed, returning to the Allenatore main screen. |
| 11 | Gioca from manager | The Milan-Genoa match selector opened. |
| 12 | Match launch | The original `G`/Gioca mnemonic transitioned the DOS program from `PCMANAG` to `MANAGER`. |
| 13 | Match presentation | `MANAGER` reached the playable pitch frame. |

The save sequence in step 6-8 was:

```text
Memorizza -> archive mask -> Memorizza -> Si/No confirmation -> Si
```

This ordering is the observed UI sequence, not an inferred menu design.

## 4. `LIGA.0` championship archive

The manager's visible **Memorizza** operation created:

| Property | Result |
|---|---:|
| Path | `TACTICS\LIGA.0` |
| Bytes | 33,471 |
| SHA-256 | `b4c548797b7b8fb890dcf300d1d8eb953a5787ae0e1ebb1ae9bf2bc260cb9272` |
| First 21-byte metadata | `ea 07 0c 00 15 00 11 00 1b 00 1b 00 14 00 02 04 90 80 95 93 00` |
| Embedded state start | offset 21 |
| Embedded header | `PC Calcio v1.0 Scudetto 94-95 - Copyright (c)1994 DINAMIC MULTIMEDIA\0` |

The 21-byte slot metadata is followed by a 33,450-byte championship-state
snapshot. It represents the state at the moment of the visible save operation.

## 5. `ACTLIG.DAT` generation

No `ACTLIG.DAT` was created by:

- entering the manager name;
- selecting Milan;
- entering the Allenatore main screen;
- saving `LIGA.0`;
- opening the Milan-Genoa match selector.

`ACTLIG.DAT` appeared only at the `PCMANAG -> MANAGER` module transition.

| Property | Result |
|---|---:|
| Path | `ACTLIG.DAT` |
| Bytes | 33,450 |
| SHA-256 | `3fd1e205cd67f6b29c32e31f8e253a6a154779efaf256f9795eb849a9b94fd87` |
| Header | `PC Calcio v1.0 Scudetto 94-95 - Copyright (c)1994 DINAMIC MULTIMEDIA\0` |

This establishes two distinct state uses:

1. `TACTICS\LIGA.0`: persistent player-selected career archive;
2. `ACTLIG.DAT`: active league snapshot passed between game modules.

The 21-byte `LIGA.0` metadata plus its embedded 33,450-byte state is not
byte-identical to the live `ACTLIG.DAT` at match launch. Comparison found:

- 33,439 matching bytes;
- 11 differing bytes;
- all differences are in offsets `0x80EB` through `0x80FF`, one byte at each
  odd offset;
- the first differing offset is `0x80EB`.

The differences therefore appear to belong to live transition/match state
appended or updated at the end of the state payload. Their field semantics
remain unknown and must be decoded from controlled transitions.

## 6. `COMFILE.DAT` expansion

The manager handoff changed `COMFILE.DAT` from the earlier 88-byte module
command:

| State | Bytes | SHA-256 |
|---|---:|---|
| `PCCALCIO -> PCMANAG` | 88 | `62b2ea9a0970cd3e3a0b5defeace240adc807a05af57d5119b74bd856e523bf8` |
| `PCMANAG -> MANAGER` | 1,830 | `de01269a6a286c7218f35517aaa9e9c4320f52c9229b4b6dad9d7d6767054917` |

The expanded file starts with the same PC Calcio season header, then a second
`PC Calcio` header, followed by command and match-state data. The first words
after the second header include:

```text
80: 7
82: 3
84: 5
86: 0
...
94: 1
...
102: 1
104: 0
106: 10
108: 31
```

The full field mapping is not yet recovered. The size expansion verifies that
`COMFILE.DAT` is both a dispatcher command and a data handoff for the launched
match module.

## 7. Captured screens

| Evidence | Meaning | SHA-256 |
|---|---|---|
| `pcmanag_000.png` | Initial name/team form | `1b8d786d5470deb718ff66ee6793647f523d7439389235e820e7c7f167dd4e24` |
| `pcmanag_001.png` | `TEST` accepted on player row | `67254e12cafc825c17da61b6e121748a0e188a61930d13768181d111cc32c4fb` |
| `pcmanag_003.png` | Milan selected; player 2 pending | `731bcf967e1a23f32335a6353eaa4a2b4a5d9cce152a1a236b8c795a777a88d8` |
| `pcmanag_005.png` | Allenatore main screen | `25a29f753813cf7a82f0f55ec0716c27bdf7e4edce0f1fd1349a4fa6efce1fbc` |
| `pcmanag_007.png` | Final save `Si/No` confirmation state | `78e6694c926691e2a39df21efbe0a3527db56fa252b5fc5e02c8a33ff4f96b81` |
| `pcmanag_008.png` | Saved archive listing after confirmation | `79a65ddd420ea9a1c5a668a3f2beb6ef5ae7baba3fd3722fd20551f765176fd7` |
| `pcmanag_011.png` | Milan-Genoa match selector | `352551f1c1d3e63c19502dbb84aec668c32ecec257f0ad8c928c8ca92bf710ef` |
| `manager_000.png` | First MANAGER pitch frame | `76ed8a132b67b2c109d30125b8a1f8c342c937c893a53e1ccc525f247b3267d5` |

## 8. Captured state files

Preserved files:

| Evidence | SHA-256 |
|---|---|
| `ACTLIG.manager-handoff.dat` | `3fd1e205cd67f6b29c32e31f8e253a6a154779efaf256f9795eb849a9b94fd87` |
| `COMFILE.manager-handoff.dat` | `de01269a6a286c7218f35517aaa9e9c4320f52c9229b4b6dad9d7d6767054917` |
| `LIGA.0` | `b4c548797b7b8fb890dcf300d1d8eb953a5787ae0e1ebb1ae9bf2bc260cb9272` |

No `GOLES.DAT`, `GGOLES.DAT`, or new `JORNADn.DBC` was generated during the
captured interval. Those artifacts require later match completion or round
progression.

## 9. Android input consequence

The original `G`/Gioca action and the visible joystick-labelled choice are
reference behaviors, not Android hardware requirements.

For the rewritten APK:

- whenever a career is active, manager **Gioca** bypasses the intermediate
  presentation chooser and invokes the original result-only simulation
  directly (approved deviation DEV-001);
- **Carica** remains an independent career-state operation; it does not imply
  or trigger a match mode;
- touch must provide every menu action and every playable-match action;
- touch must provide every in-scope manager action and result-report action;
- playable and watch-match screens are excluded and need no physical control mapping;
- keyboard and gamepad support may exist as optional convenience inputs;
- no joystick or emulator is part of installation or runtime.

The interactive/watch match paths remain valuable only as reference evidence
after DEV-001. The Android acceptance target is the result report and career
state effects, not a playable 11-a-side pitch.

## 10. Remaining work

1. Decode the 33,450-byte `ACTLIG.DAT` schema.
2. Identify the semantic fields in the 11-byte live-state delta.
3. Decode the 1,830-byte `COMFILE.DAT` match payload.
4. Complete the match and capture `GOLES.DAT` or the absence/error path.
5. Return from `MANAGER` and observe career-state re-entry.
6. Repeat with a second profile and with non-interactive/result-only mode.
7. Repeat all scenarios on the selected authoritative package when Gate A is
   no longer blocked.

The isolated DOSBox process was stopped after the generated state was copied
into the capture directory.
