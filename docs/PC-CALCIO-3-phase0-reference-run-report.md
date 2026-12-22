# PC Calcio 3 - Phase 0 isolated reference-run report

## 1. Scope and result

An isolated development-time reference run was performed on the supplied
restored PC Calcio 3 snapshot.

The run captured:

- DOSBox startup using a corrected PC Calcio 3 target;
- the copy-protection logo selector;
- one rejected logo response;
- a successful two-code path entered by the user;
- the main `PCCALCIO` menu;
- transition from menu option 6 to `PCMANAG`;
- initial `PCMANAG` career/name screen;
- creation and replacement of `COMFILE.DAT`.

This was an observational run only. It did not authenticate the restored
package, resolve missing `MANAGER.DAT` assets, or replace the blocked Gate A
release decision.

## 2. Isolation guarantees

No original package file was modified.

| Item | Protected source |
|---|---|
| Supplied archive | `C:\Users\manuele.paolantonio\Downloads\PC CALCIO 3.rar` |
| Static extracted reference | `C:\Sviluppo\PAMA\PC-CALCIO\.analysis\original\CALCIO3` |
| Mutable run copy | `C:\Sviluppo\PAMA\PC-CALCIO\.analysis\reference-run-pc-calcio-3\game` |
| Run DOSBox copy | `C:\Sviluppo\PAMA\PC-CALCIO\.analysis\reference-run-pc-calcio-3\dosbox.exe` |
| Run configuration | `C:\Sviluppo\PAMA\PC-CALCIO\.analysis\reference-run-pc-calcio-3\dosbox.conf` |
| Screenshots/state evidence | `C:\Sviluppo\PAMA\PC-CALCIO\.analysis\reference-run-pc-calcio-3\captures` |

The `.analysis` directory is ignored by Git. These files are local evidence,
not committed application assets.

Before and after the run:

- the source archive retained SHA-256
  `17222e57e47c8507b9768aaee937a2b450a372f86225494188ab236e4a7eae50`;
- all 158 extracted source members still matched the committed inventory;
- no source member was added, removed, resized, or changed.

## 3. Corrected reference configuration

The bundled `dosbox.conf` was copied outside the game tree and changed only
for development observation:

```text
fullscreen=false
windowresolution=960x720
captures=C:\Sviluppo\PAMA\PC-CALCIO\.analysis\reference-run-pc-calcio-3\captures

[autoexec]
MOUNT C "C:\Sviluppo\PAMA\PC-CALCIO\.analysis\reference-run-pc-calcio-3\game"
C:
CALCIO.EXE
```

The corrected mount replaces the invalid bundled target:

```text
MOUNT C C:\Calcio4
calcio4.exe
```

The isolated wrapper directory also contains copies of the bundled
`SDL.dll` and `SDL_net.dll`, because DOSBox must find its adjacent runtime
DLLs. The original `dosbox.conf` and original DLL/executable files were not
edited.

## 4. Captured launch and protection behavior

### 4.1 Startup

The corrected configuration launched bundled DOSBox 0.73 and executed
`CALCIO.EXE` from the isolated game copy.

The first visible game screen was the copy-protection crest selector:

- the PC Calcio logo and all 18 team crests were rendered;
- the prompt displayed a random crest position and printed page;
- the screen explicitly said
  `SELEZIONA LO STEMMA` / `DELLA PAGINA` / `DELLA RIVISTA`.

Primary evidence:

- `captures\startup-window.png`

### 4.2 Protection table recovered

Static code at the protection routine beginning near `PCCALCIO.DAT`
file offset `0x15FF0` establishes:

1. a random page index is reduced modulo 20;
2. a random crest position is reduced modulo 9;
3. the page list is read from DS offset `0x1D62`;
4. the expected crest ID is read from DS offset `0x1BFA`;
5. each page has nine expected crest IDs.

Using the mapped data-segment base, the 20 pages at file offset `0x24C42`
are 4 through 23, and the 20x9 answer table starts at file offset `0x24ADA`.

For a displayed page 5, the expected crest sequence by printed position 1-9
is:

```text
2, 13, 11, 9, 15, 10, 12, 17, 16
```

Thus:

- page 5, position 5 -> crest ID 15;
- crest IDs are 1-based in the selector;
- crest ID 15 is Fiorentina in the recovered 18-team order.

The page and answer-position selection are independent, confirming that both
displayed numbers are required inputs.

### 4.3 Rejected response

A Milan selection did not satisfy the requested challenge. The observed
behavior was:

- `PCCALCIO` exited;
- DOSBox returned to `C:\>`;
- no explanatory error dialog was displayed;
- an 88-byte `COMFILE.DAT` remained.

Evidence:

- `captures\page5-after-milan.png`
- `captures\COMFILE.invalid-run.dat`

Rejected-state `COMFILE.DAT`:

- size: 88 bytes;
- SHA-256:
  `2d836c37cef4e38b556615f9656cba917a3fdb616980321e910a46fbee2601ab`;
- NUL terminator at byte 77;
- little-endian words at offsets 78-86:
  `3, 7, 0, 0, 0`.

This establishes a hard failure/return-to-shell path for a wrong selection in
this restored build. It does not establish the behavior of an authenticated
original release.

### 4.4 Successful response

The user entered the two requested codes in the restarted selector. The run
then reached the main `PCCALCIO` menu.

Visible main-menu entries were:

1. Storia
2. Archivio
3. Seguire il Campionato
4. Partita amichevole
5. Gioco del Campionato
6. Campionato Allenatore
7. Campionato Manager

Primary evidence:

- `captures\post-protection-screen.png`

Successful entry also removed the prior invalid-run `COMFILE.DAT` before the
selected next module transition.

## 5. Module handoff

Menu option `6`, shown as **Campionato Allenatore**, was selected by keyboard.
The DOSBox title changed:

```text
PCCALCIO -> PCMANAG
```

The transition generated a new 88-byte `COMFILE.DAT`:

- SHA-256:
  `62b2ea9a0970cd3e3a0b5defeace240adc807a05af57d5119b74bd856e523bf8`;
- NUL terminator at byte 77;
- little-endian words at offsets 78-86:
  `3, 3, 3, 0, 0`.

The active `PCMANAG` screen showed:

- `INTRODUCI IL TUO NOME`;
- 18 crest/team positions;
- a blank player/manager name form;
- a virtual keyboard-like button area;
- `Carica`, `Ritorna`, and selection controls.

Evidence:

- `captures\pcmanag-loaded-live.png`
- `captures\COMFILE.pcmanag-handoff.dat`

The result confirms that `COMFILE.DAT` is an 88-byte module-control artifact
in this restored package, not a complete career save. The exact semantic
meaning of every non-command field still requires per-transition fixtures.

The first command/field mapping in `CALCIO.EXE` remains consistent with the
prior static trace, but the run demonstrates that values at offsets 78, 80,
and 82 can differ between protection failure and a valid manager handoff.

## 6. Generated-file behavior

Comparing the mutable run tree to its pre-launch baseline:

| File | Baseline | After valid handoff | Result |
|---|---|---|---|
| `COMFILE.DAT` | absent | 88 bytes, hash `62b2...23bf8` | Created by module handoff |
| `ACTLIG.DAT` | absent | absent | Not generated by observed path |
| `GOLES.DAT` | absent | absent | Not generated before a match |
| `GGOLES.DAT` | absent | absent | Not generated before a match |
| `JORNAD1.DBC` | existing 1,259 bytes | unchanged | Static supplied file |
| All other baseline members | 158 tracked files | unchanged | Original assets are read-only in practice |

The observed path generated no new file other than `COMFILE.DAT`.
`ACTLIG`, goal, and later-round files require manager setup and/or match
scenarios.

## 7. Gate A impact

The reference run improves Gate A evidence but does not close Gate A:

| Check | Updated conclusion |
|---|---|
| Launch procedure | Partially verified with the isolated corrected config |
| Copy-code path | Behavior captured for invalid and valid responses |
| Module dispatch to `PCMANAG` | Dynamically verified |
| `COMFILE.DAT` generation | Dynamically verified as an 88-byte handoff artifact |
| Authoritative package provenance | Still blocked |
| Five missing EMP resources | Still blocked |
| Match/career state generation | Not reached |

Gate A remains blocked because:

- the package is still self-described as restored;
- the five hard-coded missing match assets are still unresolved;
- no authoritative member-level release manifest is available;
- the observed manager and match paths are not yet complete.

## 8. Captured evidence manifest

| Evidence | SHA-256 |
|---|---|
| `startup-window.png` | `97483d4207bb141a225197378840177550478c2bc9061b4744ec86c5504ca83d` |
| `page5-after-milan.png` | `94c95dc0f40ba0e07063b74c3e8bcc728ff81f72cbb7fa92928956dff86ac6ab` |
| `post-protection-screen.png` | `73230f9f1071122292ee6dd3222b079272a09a09eb5d72830b95487058c8312e` |
| `pcmanag-loaded-live.png` | `09bb579688432bcc48d3584a842db2fdb1869562ba692ae3a6e32837061a82ea` |
| `COMFILE.invalid-run.dat` | `2d836c37cef4e38b556615f9656cba917a3fdb616980321e910a46fbee2601ab` |
| `COMFILE.pcmanag-handoff.dat` | `62b2ea9a0970cd3e3a0b5defeace240adc807a05af57d5119b74bd856e523bf8` |

The image captures are local, GUI-session-dependent evidence. Their hashes
are preserved here so they can be compared if the final authoritative
package is later selected and the session is repeated.

## 9. Cleanup and preservation

The isolated DOSBox process was stopped by its exact process ID after
capture. The mutable run directory was retained because it contains the two
`COMFILE.DAT` variants and GUI captures. A future authoritative-reference
campaign should start from a fresh copy and record a new baseline manifest.

| Workflow responsibility | State |
|---|---|
| Assistant local work | `phase-0/specification`; uncommitted |
| User push | Blocked because no Git remote is configured |
| User MR | Blocked because no remote/target branch is configured |
