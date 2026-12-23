# Campionato Manager: first playable-loop reference

The reference is the local restored **PC Calcio v1.0, Scudetto 94/95**
Italian DOS snapshot. The verifier pins the launcher, menu, manager executable,
and two league data inputs by SHA-256. These identify the tested snapshot, not
an authenticated retail release. The run used an isolated copy and the normal
startup; it did not use the older modified launcher or the Allenatore career.

The private evidence is in `.analysis\manager-reference` in the rewrite
worktree. No DOS files, saves, or screenshots are included in this reference
commit. From the rewrite worktree, with Python and Unicorn 2.1.4:

```powershell
python tools\verify_manager_reference.py
```

For the Kotlin match-policy differential, export the verified numeric cases
to the ignored analysis directory and run the JVM test:

```powershell
python tools\verify_manager_reference.py --engine-fixture .analysis\manager-match.tsv
.\gradlew.bat :engine:test '-PreferenceFixture=.analysis\manager-match.tsv'
```

## Reproduce the flow

1. Launch the unmodified DOS game normally. Select **7, Campionato Manager**.
   At the blank setup, type `REF`, confirm the name, select **Juventus**, and
   choose **Continua** without setting up a second manager. The hub shows
   **Brescia – Juventus**, **Giornata 1**. **Carica** and **Ritorna** are
   separate controls; **Continua** is inactive when no manager is configured.
2. Save slot 0 from **Memorizza**. Confirm **Sì**; the archive stays open
   until dismissed. In **Formazione**, swap Ravanelli (position 11) and
   Tacchinardi (14), return, and save to slot 1.
3. Exit to the original main menu, reenter Campionato Manager, and verify
   that the form is blank despite both saves. Choose **Carica**, slot 1,
   **Carica**, **Sì**, then acknowledge the separate **OK** message. Verify
   Tacchinardi at 11 and Ravanelli at 14 and resave the loaded career to slot 2.
4. Choose **Gioca**, select **Risultato** in DOS, and choose **Gioca** in
   the selector. Continue through the lineup and the full-time report. The
   report shows score, scorers, cards, and gate data. Acknowledge any next-turn
   messages. The hub now shows **Juventus – Bari**, **Giornata 2**; save to
   slot 3. Exit cleanly before copying the four files: DOS buffers archive
   writes and a copy made while the archive dialog is open can be truncated.

The filenames `before-formation.liga`, `after-formation.liga`,
`after-reload.liga` and `after-round.liga` in `states` correspond to slots 0–3.
Save timestamps and random match outcomes can vary in a new run. The verifier
checks the exact recorded run, not arbitrary repeats. Its Manager archive
projection deliberately does not infer a general parser for the extra sections.

## Regular-season results and turn order

The same `-PreferenceFixture` export supplies the regular-season schedule,
recorded scores and published first-round standings. The Kotlin test resumes at
Brescia–Juventus using the recorded stock scores, stops on the managed report,
and then steps the intervening computer fixtures until Juventus–Bari. The saved
score ledger has 14 matches at that turn, but **Classifica** counts just the
first nine and **Risultati** leaves every second-round score blank. The test
compares all 18 standings rows and the nine published first-round scores.

The regular-season turn code consumes already-prepared lineups and returns
each match outcome; it does not select CPU lineups, apply preflight, persist a
career, resolve multiple managers, or implement playoffs. The recorded-score
test checks scheduling and publication, not player preparation or a full
original-season simulation. The seeded eight-match comparison still tests the
original match routine separately.

## Original Tattiche edit and reload

The private tactics fixtures extend the saved Juventus–Bari turn. In the
original hub, open **Tattiche** and select starter 2. In **Posizione di
Difesa**, drag the circular marker from `(2, 5)` to `(4, 3)` and click
**Termina**. This returns to the full pitch with the edit still applied.
**Memorizza** writes the separate tactic archive, with the manager name
in the **Giocatore** column; the championship archive also retains the
edit. Selecting a preset and then loading the custom tactic restores the
custom marker. Explicitly reopening the championship restores it too.

After reopening, a defence-training decrement changes its stored value
from 25 to 24. Moving starter 2's attack marker from `(5, 5)` to `(6, 4)`
and accepting a tactic overwrite updates the archive. From the resulting
career, another defence-training decrement followed by a preset change
and confirmed **Annulla** restores the prior tactic matrix but leaves
training at 23. The tactic and career archives agree on the committed
coordinates. These cases do not establish training progression, legal
drag bounds for other players, or an effect on simulated scores.

To run both original-to-Kotlin comparisons, set `$reference` to the
pinned Manager reference directory and `$evidence` to the directory with
the private tactics fixtures. With both fixture properties supplied,
neither original comparison is skipped:

```powershell
python tools\verify_manager_reference.py --reference $reference --engine-fixture "$evidence\engine-match.tsv"
python tools\verify_manager_tactics.py --reference $reference --evidence $evidence --engine-fixture "$evidence\engine-tactic.tsv"
.\gradlew.bat :engine:test "-PreferenceFixture=$evidence\engine-match.tsv" "-PtacticReferenceFixture=$evidence\engine-tactic.tsv"
```

The tactics verifier pins both tactic files and the three post-edit
career saves. It checks all matrix words, the owner and name, the
training values, and unchanged scheduled results. The Kotlin test
compares the editor's matrix transitions. It does not test an Android
screen or Android save/load.

## Android acceptance

- Start in blank Manager setup even when a save exists. Use distinct touch
  actions for **Carica**, **Ritorna**, and **Continua**. Match the original
  setup, hub, formation, and archive interactions in fullscreen landscape.
- Preserve the lineup mutation through an app restart and explicit load.
  Bind headings and opponent details to state; verify both the away and home
  fixtures in this test, not only a fixed opening screen.
- **Gioca** still applies the lineup preflight, then uses **Risultato** without
  displaying the match-type selector. Do not remove the subsequent report or
  its **Continua**. In the recorded DOS run, Juventus drew 3–3, the next turn
  showed a television-rights notice and a lineup warning, and five other
  Giornata 2 fixtures had already been played before Juventus–Bari.
  Matchday completion and preparation for the next managed fixture are
  distinct state changes; do not make those notices unconditional.
- For deterministic engine comparison, use the saved post-reload state and
  seed `1234`, running the eight unplayed Giornata 1 fixtures in index order
  through the original 16-bit match routine. The first is Brescia 2–4 Juventus;
  final RNG after eight is `921346230`. This checks the match routine, not the
  DOS-time seed, GUI event order, later-round scheduling, economy, or Android.
- On a physical phone, exercise the complete loop by touch and compare the
  dynamic report, saved state, and subsequent hub. Neither a screenshot nor a
  build alone meets this gate.
