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
