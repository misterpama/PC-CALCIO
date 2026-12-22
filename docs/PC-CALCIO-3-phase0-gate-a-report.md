# PC Calcio 3 - Phase 0 Gate A reference-package acceptance report

## 1. Gate result

**Gate A: BLOCKED.**

The supplied archive is accepted as a reproducible **local research snapshot**.
It is not accepted as the authoritative release baseline for an
"identical" Android rewrite.

Reasons:

1. The package identifies itself as a third-party restoration.
2. Five filenames embedded in `MANAGER.DAT` asset-loading tables are absent
   from the archive.
3. No trustworthy original-media manifest or exact independent release match
   has been established.
4. The bundled `dosbox.conf` targets `C:\Calcio4` and `calcio4.exe`, not this
   package's `C:\CALCIO3` and `CALCIO.EXE`.
5. The original launch, copy-code prompt, and runtime-generated files have not
   been captured and verified.

The result is not a rejection of the package's research value. It means that
pixel, behavior, and rule differences cannot yet be attributed to the
selected original release rather than to a restoration artifact or missing
resource.

## 2. Decision rule

Gate A passes only if all of the following are true:

- the source release is identified from trustworthy provenance;
- the archive and all members match a recorded reference fingerprint;
- all static and runtime-required resources are accounted for;
- the package launches in the selected reference environment;
- copy-code behavior is documented;
- `ACTLIG.DAT`, `COMFILE.DAT`, goal, and round files have been generated and
  captured;
- differences from any other available release are explained.

The current package fails the provenance, completeness, launch, and
configuration criteria. It is therefore retained as research evidence but not
frozen as the authoritative fidelity oracle.

## 3. Reproducibility checks

### Supplied archive

Archive path:

`C:\Users\manuele.paolantonio\Downloads\PC CALCIO 3.rar`

| Property | Result |
|---|---:|
| Size | 3,593,735 bytes |
| MD5 | `6077270436D44ED5E9C8F9DE6C8F29BF` |
| SHA-1 | `2F1A17468133996CBB3504736674032BF02C5046` |
| SHA-256 | `17222E57E47C8507B9768AAEE937A2B450A372F86225494188AB236E4A7EAE50` |
| Root | `CALCIO3` |
| File members | 158 |
| Expanded file bytes | 8,768,025 |

The archive was re-listed successfully. Every one of the 158 extracted files
matches both the recorded byte count and SHA-256 in
`PC-CALCIO-3-phase1-inventory.csv`. There are no missing, mismatched, or extra
extracted files relative to that inventory.

This proves reproducibility of the supplied RAR. It does not prove authenticity.

### Internal executable identity

`CALCIO.EXE` embeds:

```text
--- PC CALCIO v1.0 Campionato 94-95 ---
```

The primary DOS modules are:

| Module | Bytes | SHA-256 |
|---|---:|---|
| `CALCIO.EXE` | 18,542 | `77ee3caafd0eb666032ef8096cd8fc1622d0ee71fb52d12ba7499636ac057718` |
| `PCCALCIO.DAT` | 174,162 | `aa4b5dc0e4b496869606d21754bd3b12b313d9b1d1f1b551f08223bdfb4e657e` |
| `PCMANAG.DAT` | 233,644 | `7824de6e21c1148a2c1846d3692b4778e57f7cb9e1a9d098a2365d035de4cd79` |
| `MANAGER.DAT` | 83,842 | `66351a17d4afde111e92435d8280a78449eb1d14f69f5e64e09ce13d3dc5240e` |
| `HISTORY.DAT` | 105,746 | `bbab7365fcd9002bc9491e78865d317a57ac1ead0436af3acfc25385a016500b` |

The binary/database timestamps predominantly cluster from late 1994 through
March 1995. The restored launch materials differ:

- `CALCIO.EXE`: archive timestamp April 17, 2020;
- `CODICI\Pagina-*.JPG` and `ISTRUZIONI.txt`: April 17, 2020;
- `dosbox.exe`, `SDL.dll`, and `SDL_net.dll`: May 27, 2009;
- `dosbox.conf`: November 8, 2017.

A 2020 file timestamp does not alone prove that executable code was changed,
but it does prevent treating this package as an untouched contemporary
distribution.

## 4. Third-party restoration evidence

`ISTRUZIONI.txt` explicitly states:

```text
PC CALCIO 3 VERSIONE ORIGINALE 'RESTAURATA' A CURA DI OPABUMNI
```

It instructs the user to copy `CALCIO3`, drag `CALCIO.EXE` onto DOSBox, and
enter codes from the `CODICI` folder.

The bundled `dosbox.conf` instead contains:

```text
MOUNT C C:\Calcio4
C:
calcio4.exe
```

Therefore the launcher instructions and bundled configuration disagree.
The configuration is not evidence for the authoritative PC Calcio 3 startup
procedure and is not accepted as a reference environment definition.

## 5. Independent catalogue comparison

No official signed media manifest, publisher checksum, or exact independently
verified release match was found during Gate A.

Two public catalogue records were checked only as provenance evidence; no
game binaries from those locations were downloaded:

1. Internet Archive item `PcCalcio9495`, metadata endpoint
   `https://archive.org/metadata/PcCalcio9495`:
   - `Pc Calcio 94-95.rar`;
   - 1,835,394 bytes;
   - 152 inner files;
   - SHA-1
     `2eb3f1ff25c1ddc75f0955979fa547fb15b03c38`;
   - no published claim in the metadata establishes an official master image.

2. Internet Archive item `002905-PcCalcio`, metadata endpoint
   `https://archive.org/metadata/002905-PcCalcio`:
   - two-disk PC Calcio collection;
   - explicitly marked **Status: Modified**;
   - described as v1.0 / PC Futbol;
   - disk SHA-1 values
     `3f796e7c67ebb90031c31e459eda67d883404346` and
     `4df7c224f729000ab396172fb369028a03b0b057`.

Neither catalogue matches the supplied archive fingerprint or establishes the
identity of a pristine release. The public comparison package's 152-file count
also does not match this archive's 158 files. Gate A therefore cannot use
either source to certify the local package.

External metadata access date: 2026-12-21.

## 6. Static resource completeness

### Hard-coded EMP table failures

`MANAGER.DAT` contains two contiguous NUL-terminated EMP loading tables.
Every member of the table is expected to be available to the table-driven
loader unless a later conditional path is shown not to select it.

| Table file offset | Entries | Present | Missing |
|---:|---:|---:|---|
| `0x01236E` | 24 | 23 | `SATRAPA.EMP` |
| `0x013CC6` | 34 | 30 | `CABEZA.EMP`, `CHILENA.EMP`, `ATRAPA.EMP`, `PORTERIA.EMP` |

The first table contains the small `S...EMP` action set. The second contains
the full-size action and match-object set. The five missing names occur in the
same tables as the present `SWALK`, `RUN`, `KICK`, `DOVES`, `PANDA`, `BALL`,
`SHADOW`, and other match assets. They are not merely strings found in an
unrelated diagnostic message.

No copy of any of the five files exists elsewhere in the 158-member archive.

Current disposition:

| Missing file | Static evidence | Package decision |
|---|---|---|
| `ATRAPA.EMP` | In the 34-entry main match-action table | Unresolved required-resource candidate |
| `CABEZA.EMP` | In the 34-entry main match-action table | Unresolved required-resource candidate |
| `CHILENA.EMP` | In the 34-entry main match-action table | Unresolved required-resource candidate |
| `PORTERIA.EMP` | In the 34-entry main match-action table | Unresolved required-resource candidate |
| `SATRAPA.EMP` | In the 24-entry small-action table | Unresolved required-resource candidate |

The filenames suggest goalkeeper/catch, header, bicycle-kick, and goal-frame
actions, but filename semantics are not acceptance evidence. A controlled
loader trace is still required to identify whether all five are always loaded,
conditionally loaded, or dead entries in this release.

Until a reference trace proves the paths unreachable, the five gaps prevent
claiming the whole original package is complete. Under the approved Android
scope, they no longer block manager/result-only implementation because that
path does not use the playable `MANAGER.DAT` module. They remain a reference
and historical package-completeness issue.

### Expected runtime-generated files

The following absent files are referenced by the modules but are classified
as runtime state candidates rather than immediate package corruption:

| Filename | Module references | Expected purpose | Gate requirement |
|---|---|---|---|
| `ACTLIG.DAT` | Launcher, main, manager, history | Active league/career state | Generate in a controlled run and decode. |
| `COMFILE.DAT` | All module transitions | Module handoff/control state | Capture at every dispatcher transition. |
| `GOLES.DAT` | Manager and match modules | Goal/event output | Capture after controlled matches. |
| `GGOLES.DAT` | Career manager | Global/accumulated goal output or related state | Determine exact relation to `GOLES.DAT`. |
| `JORNAD%d.DBC` / `JORNADx.DBC` | Main information module | Round-specific database, with `JORNAD1.DBC` supplied | Capture generated rounds and decode file-count/overwrite behavior. |

These are not accepted as proof of a complete runtime until generated and
observed. Their absence from the supplied static archive is consistent with
state being created after launch.

### Copy-code material

The archive includes `Pagina-4.JPG` through `Pagina-23.JPG`, twenty sequential
code-page images. Visual inspection shows a numbered 1-9 row and source-strip
branding. The restored instructions say that the requested codes are in the
`CODICI` folder.

Pages 1-3 are absent, but no code or static module reference proves that they
are required at runtime. They are therefore recorded as a provenance gap, not
as a confirmed game-asset failure.

The valid prompt sequence, page selection, repeated-code behavior, failure
path, and whether this protection was changed in 2020 remain unverified until
a reference launch.

## 7. Package acceptance checklist

| Check ID | Criterion | Result | Evidence/impact |
|---|---|---|---|
| GA-01 | Supplied archive fingerprint is reproducible | Pass | Three hashes recorded; expected SHA-256 matches. |
| GA-02 | Extracted member inventory is internally consistent | Pass | 158/158 names, sizes, and hashes match; no extras. |
| GA-03 | Internal title identifies a season/release | Pass | `PC CALCIO v1.0 Campionato 94-95`. |
| GA-04 | Package provenance is independently authenticated | Fail | Restoration is self-declared; no official manifest or exact independent match. |
| GA-05 | Complete historical release can be selected from evidence | Fail | Independent catalogues differ and are themselves modified/unverified. |
| GA-06 | All in-scope manager/result resources are present | Partial | Five files are absent, but they belong to the now-excluded playable `MANAGER.DAT` path; verify no manager/direct-result path reaches them. |
| GA-07 | Runtime state inputs are generated and understood | Not run | `ACTLIG`, `COMFILE`, goals, and round files have not been captured. |
| GA-08 | Reference launch procedure is verified | Not run | Instructions/config conflict; no controlled launch trace. |
| GA-09 | Copy-code sequence is complete and understood | Unresolved | Twenty page strips present; prompts and missing pages 1-3 unverified. |
| GA-10 | Required emulation package is isolated from game release | Pass | DOSBox/SDL are identifiable support wrappers and will not ship in the APK. |
| GA-11 | Mismatched PC Calcio 4 configuration is excluded | Pass as policy / fail as package | It is not authoritative; a separate PC Calcio 3 launch profile is required. |
| GA-12 | Gate is ready to freeze reference data | Fail | Blocking checks remain. |

## 8. Authoritative package decision

### Accepted now

The supplied RAR is the authoritative **local snapshot** for:

- continuing static reverse engineering;
- retaining an immutable file/hash inventory;
- developing decoders;
- comparing decoded records and resources;
- creating non-release research prototypes.

### Not accepted

The supplied RAR is not yet authoritative for:

- claiming pixel-identical behavior;
- claiming complete match action coverage;
- claiming exact game rules or probabilities;
- freezing final APK assets;
- signing off a fully identical public release.

## 9. Required Gate A remediation

1. Obtain a provenance-backed PC Calcio 3 original/restored package from a
   source whose release identity and redistribution status can be documented.
2. Record a trusted manifest before extraction and preserve it separately from
   this snapshot.
3. Compare all module, database, resource, and launcher hashes at member level.
4. Obtain `ATRAPA.EMP`, `CABEZA.EMP`, `CHILENA.EMP`, `PORTERIA.EMP`, and
   `SATRAPA.EMP`, or prove by trace that no manager/direct-result path loads
   them. They remain required only if the excluded playable-match scope is
   later re-enabled.
5. Create a dedicated PC Calcio 3 DOSBox profile in an isolated development
   environment; do not use the bundled PC Calcio 4 target.
6. Capture first launch, copy-code prompts, successful entry, module dispatch,
   and all file creation.
7. Run controlled scenarios to generate and hash `ACTLIG.DAT`, `COMFILE.DAT`,
   goal files, and round files.
8. Decide whether the 2020 launcher/code material represents a functional
   patch and compare its behavior with any trusted original launcher.
9. Re-run the Gate A checklist and freeze the selected snapshot only when all
   release/asset blockers are closed.

## 10. Next gate condition

Gate B (screen completeness) must not begin from this package alone. It may
begin exploratory capture, but its final baselines cannot be signed off until
Gate A identifies the authoritative release and accounts for all missing
resource paths.

An isolated run against the supplied snapshot has now captured startup,
copy-code rejection/success, the `PCCALCIO` menu, `PCCALCIO` to `PCMANAG`
dispatch, and `COMFILE.DAT` generation. That run partially satisfies
GA-07/GA-08/GA-09 but does not remove the package-authenticity or missing-asset
blockers. See `docs\PC-CALCIO-3-phase0-reference-run-report.md`.

A continuation run created one `TEST`/Milan manager, saved
`TACTICS\LIGA.0`, entered the match flow, and captured `ACTLIG.DAT` plus the
expanded 1,830-byte `COMFILE.DAT` during `PCMANAG -> MANAGER`. This strengthens
GA-07 but still leaves goal and round state uncaptured. See
`docs\PC-CALCIO-3-phase0-manager-reference-run.md`.

| Workflow responsibility | Current state |
|---|---|
| Assistant work and local commit | Local `phase-0/specification` branch; no commit has been created. |
| User push | Blocked: no Git remote is configured. |
| User MR | Blocked: no remote or target branch is configured. |
