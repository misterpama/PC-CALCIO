# PC Calcio 3 - static audio mode analysis

## Scope and method

This analysis used static bytes and 16-bit x86 disassembly of:

- `CALCIO.EXE`
- `PCMANAG.DAT`
- `MANAGER.DAT`

The original game was not executed. No DOSBox process, emulation, dynamic trace, or original runtime asset was used.

Confidence labels:

- **Verified**: directly established from executable control flow, module dispatch, data layout, or call arguments.
- **High-confidence inference**: the behavior is established, but the original user-facing label is stored graphically or otherwise not available as plaintext.
- **Unknown**: not established by this static pass.

## Result

| Match choice in `PCMANAG.DAT` | Static behavior | VOC behavior |
|---:|---|---|
| `0` | Preserves team-derived control; launches `MANAGER.DAT` | **Audio-capable match presentation** |
| `1` | Forces both control-mask bits (`0x47d1 = 3`); launches `MANAGER.DAT` | **Audio-capable watched match presentation** |
| `2` | Takes the internal simulation path and does not launch `MANAGER.DAT` | **No VOC path; result-only presentation** |

The `0`/`1` labels are a high-confidence inference:

- `0` is the interactive/play path because match code retains the control mask calculated from team records.
- `1` is the watch path because match code replaces that mask with `3`, covering both teams, and bypasses the normal human-team distinction.
- The three UI choices are stored as graphical/control-resource IDs `0x64`, `0x65`, and `0x66`; their literal text is not present at those references.

The result-only behavior for choice `2` is verified independently of the UI label: that branch never sets the launcher command that selects `MANAGER.DAT`.

## Module handoff

### `CALCIO.EXE` command dispatch

The launcher reads a 16-bit control command from `COMFILE.DAT`, then uses a seven-entry jump table at `CALCIO.EXE` file offset `0x4067`.

| Input command | Internal launcher branch | Module |
|---:|---:|---|
| `0` or `1` | `0` | `PCCALCIO.DAT` |
| `2` | `1` | `MANAGER.DAT` |
| `3` | `2` | `PCMANAG.DAT` |
| `4` | `3` | No module-launch block in the observed dispatcher |
| `5` | `4` | No module-launch block in the observed dispatcher |
| `6` | `5` | `HISTORY.DAT` |

The `MANAGER.DAT` launch block is around `CALCIO.EXE` file offset `0x3f58` and uses the pathname stored at data offset `0x228`.

### `PCMANAG.DAT` match choice

The manager UI stores the match-presentation choice in `DS:[0x3626]`.

Control IDs are converted directly to values:

```text
selected ID 0x64 -> 0x3626 = 0
selected ID 0x65 -> 0x3626 = 1
selected ID 0x66 -> 0x3626 = 2
```

The decision is repeated in multiple match-flow paths. The representative code around `PCMANAG.DAT` file offset `0x16c0a` is:

```text
cmp word [0x3626], 2
je  direct_result_path
mov word [0x361c], 2
```

Equivalent checks exist around:

- `0x17c4c`
- `0x18967`
- `0x191e6`
- `0x2143d`

`DS:[0x361c]` is the launcher-command field written to `COMFILE.DAT`. As established above, command `2` selects `MANAGER.DAT`.

For choice `2`, the branch instead calls the internal simulation routine and does not set the `MANAGER.DAT` launcher command. This is the verified result-only path.

## Transfer of mode into `MANAGER.DAT`

`PCMANAG.DAT` writes the following control words in sequence:

| `COMFILE.DAT` offset | `PCMANAG` variable | `MANAGER` load address |
|---:|---:|---:|
| 80 | `0x361c` | `0x3516` |
| 82 | `0x1d30` | `0x3518` |
| 84 | `0x361e` | `0x351a` |
| 86 | `0x3620` | `0x351c` |
| 88 | `0x3622` | `0x351e` |
| 90 | `0x3624` | `0x3520` |
| 92 | `0x3626` | `0x3522` |
| 94 | `0x3628` | `0x3524` |
| 96 | `0x362a` | `0x3526` |
| 98 | `0x362c` | `0x3528` |
| 100 | `0x362e` | `0x352a` |

In `MANAGER.DAT`, the loaded choice at `0x3522` is used as follows:

- If it is `1`, `DS:[0x47d1]` is set to `3`.
- If it is `0`, the normal team-derived control mask is retained.
- Later match code tests `DS:[0x47d1]` against the current-team bit in `DS:[0x47cf]`.

This supports the play/watch interpretation, but the graphical option labels should still be captured from a reference run before the label names are treated as fully verified.

## VOC loading

`MANAGER.DAT` copies the following audio-related COMFILE values:

```text
[0x3526] -> [0x47db]  VOC-set selector
[0x3528] -> [0x46ed]  sound flag
[0x352a] -> [0x46ec]  sound flag
```

At `MANAGER.DAT` file offset `0x1177f`, a loader routine iterates a contiguous table of 13-byte VOC filenames beginning at data-segment offset `0x00fd`.

| Index | Filename |
|---:|---|
| 0 | `V11KICK.VOC` |
| 1 | `V11SKICK.VOC` |
| 2 | `V11IN.VOC` |
| 3 | `V11STICK.VOC` |
| 4 | `V11FOUL.VOC` |
| 5 | `V11REF.VOC` |
| 6 | `V11END.VOC` |
| 7 | `V08GOAL.VOC` |
| 8 | `V08ENV.VOC` |
| 9 | `V08OOH.VOC` |
| 10 | `V08OE.VOC` |

The loader count is:

- `9` if `DS:[0x47db] != 0`;
- `11` if `DS:[0x47db] == 0`.

Thus the last two files, `V08OOH.VOC` and `V08OE.VOC`, are conditionally omitted by one of the preserved sound/configuration settings. The static pass establishes the condition but not the exact user-facing name of that setting.

VOC initialization occurs during `MANAGER.DAT` startup before the match state is run. It is not performed by `PCMANAG.DAT` itself.

## VOC playback wrapper

The generic playback wrapper begins at `MANAGER.DAT` load offset `0x2edd`.

It:

1. checks current playback state and the two sound flags;
2. stops current playback through driver command `8` when required;
3. looks up the loaded buffer for the requested VOC index;
4. calls the CT-Voice driver entry through command `6`.

The static call sites pass the following indices:

| Index | Observed call-site values |
|---:|---:|
| 0 | `V11KICK.VOC` |
| 1 | `V11SKICK.VOC` |
| 2 | `V11IN.VOC` |
| 3 | `V11STICK.VOC` |
| 4 | `V11FOUL.VOC` |
| 5 | `V11REF.VOC` |
| 6 | `V11END.VOC` |
| 7 | `V08GOAL.VOC` |
| 8 / 9 / 10 | `V08ENV`, `V08OOH`, or `V08OE` selection |

These are event-driven calls distributed through the match simulation and presentation code. No equivalent VOC wrapper or `.VOC` filename reference exists in `PCMANAG.DAT`.

## Verified mode-to-audio mapping

### Result-only match

**Verified:** choice `2` remains in `PCMANAG.DAT` and uses the internal result/simulation routine. It does not set launcher command `2`; therefore `MANAGER.DAT` is not entered and the VOC loader/playback path is not reached.

### Played match

**High-confidence mapping:** choice `0` sets launcher command `2`, enters `MANAGER.DAT`, and preserves the normal team-control mask. The VOC loader runs and event playback is possible, subject to sound/configuration flags.

### Watched match

**High-confidence mapping:** choice `1` sets launcher command `2`, enters `MANAGER.DAT`, and overrides the team-control mask to `3` so neither normal one-team interaction distinction is retained. The VOC loader and match-event playback path are the same as for a played match, subject to sound/configuration flags.

The audio path itself does not branch on the play/watch choice after startup; the mode affects control behavior, while the shared event code invokes the same VOC wrapper.

## Remaining evidence gap

### Match panel and labels

The first panel traced during this work was a different UI: a 352x320
`PC Calcio - NOTIZIE` dialog whose `R` return control and vertical controls
also use IDs in the `0x64` range. That dialog is **not** the match-mode
selector and must not be used to infer those labels.

The actual match selector is the screen-building function beginning at
`PCMANAG.DAT` load offset `0xA5A5`. It uses:

1. A GRC-format drawing stream at `PCMANAG.DAT:0x30C80` (`DS:0x0A50`):
   nine six-word drawing commands plus an `0xff` terminator.
2. A five-record control table at `PCMANAG.DAT:0x30CF8` (`DS:0x0AC8`).
   Each record is 24 bytes and contains x/y/width/height, state count,
   control ID, two GFX offset/length pairs, and a callback pointer.
3. Five controls on a 640x480 surface.

| Control ID | Rectangle | GFX states | Role |
|---:|---|---|---|
| `0x64` | `27,317,85,64` | `0x67F0` and `0x6FE1`, 6 bytes each | mode `0`, play |
| `0x65` | `113,317,89,64` | `0x77D2` and `0x807B`, 6 bytes each | mode `1`, watch |
| `0x66` | `203,317,89,64` | `0x8924` and `0x91CD`, 6 bytes each | mode `2`, result only |
| `0x67` | `456,317,75,64` | `0x9A76` and `0xA1AF`, 6 bytes each | auxiliary control |
| `0x68` | `532,317,75,64` | `0xA8E8` and `0xB021`, 6 bytes each | auxiliary control |

The six-byte values are low/high 32-bit offsets into `GFX00.DAT`, not ASCII
strings. Their target records are now decoded. Neither the resources nor
`PCFRES00.GRC` provides literal match-mode captions that can be claimed as
text.

The ID-to-behavior mapping is nevertheless verified:

```text
0x64 -> 0 -> enter MANAGER with normal team control      -> play
0x65 -> 1 -> enter MANAGER with both control bits set    -> watch
0x66 -> 2 -> remain in PCMANAG/internal simulation        -> result only
```

The English terms "play", "watch", and "result only" describe the verified behavior. The exact Italian captions displayed by the original UI are **not verified from text extraction**. They are likely pre-drawn graphics or graphics-drawn control content, and recovering their literal wording requires a working `GFX00.DAT` image decoder or calibrated rendered-screen/OCR evidence.

`tools\research_manifest.py --decode-gfx-controls-dir ...` now decodes the
actual control graphics:

- the table's low/high words resolve to 32-bit `GFX00.DAT` offsets;
- each target starts with a 9-byte header:
  `type=1`, `uint16 width`, `uint16 height`, `4`, plus three reserved bytes;
- pixel data is four row-interleaved MSB-first bitplanes;
- the first 16 colors from `PAL1.BBM` are used as the recovered UI palette;
- GRC opcode `1` fills a rectangle, `2` draws a horizontal line, `3` a
  vertical line, and `6` an outline;
- selected modes use the alternate control resource.

The tool writes all three selectable states:
`match-mode-panel-selected-0.png`,
`match-mode-panel-selected-1.png`, and
`match-mode-panel-selected-2.png`, plus the metadata
`match-mode-panel.json`. `match-mode-panel-structure.png` is the mode-0 alias.

The decoded button artwork itself identifies the three modes visually: a
football pitch, a stadium/television view, and a scoreboard/crowd view. There
is no separate literal caption string in these resources. The `0-2` visible
in the result artwork is encoded pixels inside the scoreboard image.

The surrounding 640x480 screen also renders:

- the four static header/decorative GFX records;
- `SPAREGGIO` when `--playoff` is selected;
- home and away names with the embedded `PCMANAG.DAT:0x36A08` font;
- crests resolved from explicit `--home-team-id` / `--away-team-id` values.

The team-name source is runtime data, not an archive constant. The original
code copies names from the selected match record into `DS:0x918E` and centers
them at x=192 and x=448, y=91. The renderer therefore accepts explicit
`--home-team` and `--away-team` values; omitted values are visibly marked
placeholders. Team IDs follow the 18 encrypted team records in
`CAL94951.DBC`: each record contributes a 32-bit `CAL94951.DGF` offset.
The loader copies that resource through 16-byte `DS:0x9ABA` slots, indexed by
`team_id * 16`. At each DGF reference, the crest resource is a 16-color RGB
palette followed by a 9-byte 4-plane GFX header and row-interleaved pixels.
The selector draws those resources at `(16,61)` and `(574,61)`.

The mapping is complete for the 18 built-in teams, but the package still does
not contain a current fixture state. Team IDs therefore reconstruct an
explicit fixture; they do not infer the user's active home and away selection.

No claim in this report assumes that `V08ENV`, `V08OOH`, or `V08OE` has a more specific semantic role than its filename and call index establish.

