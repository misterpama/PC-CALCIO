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
The movement arrows for those 18 rows compare the saved prior rank to the
first published table, with Milan leading and Juventus highlighted. A
constructed later-round test verifies that the preceding published table
is used and that partial rounds never affect the arrows.

The stock fixture also compares the Juventus position 11/14 swap, the unavailable
starter at the next turn, and the original Brescia match-report gate figures.
The match gate uses the stored home-rank index, ticket price and advertising
price. It does not update cash. Television rights are also distinct from gate
revenue. The settlement at `0x1762c` compares the raw award round to the fixture
round, so the initialized zero marker yields an 850 million lire credit on
matchday 1 without a notice. On that manager's next hub visit, `0xc9af`
recomputes the balance without the television line. Thus the credit survives
temporarily for a manager who has not returned to their hub, but not for the
manager whose next hub has already been opened. The two-manager snapshots
verify both cases. Later awards update the count and scheduled round on hub
entry without crediting cash there, and the notice precedes any lineup warning.

## Headless full-season differential

The optional season export starts from the same **Campionato Manager**
post-reload save, with one result already recorded, and executes the original
result routine for all 305 remaining fixtures. Between calls it uses the
recovered player-status mutation, not the DOS UI or a new CPU lineup policy.
The Kotlin replay runs through `ManagerCareer`, checks both lineups and
availability at each fixture, every score and incident, every RNG handoff, the
final 18-row table and each player's final roster/status data. It saves and
explicitly reloads the Juventus–Bari turn before continuing through all 34
rounds. It finishes with 306 results, club ID 3 as the outright champion and RNG
`3433863275`. The restart check retains the manager, formation and tactic,
clears results and temporary player statuses, and resumes at the first managed
fixture of the next season after playing the opening computer fixture.

```powershell
python tools\verify_manager_reference.py --reference $reference --engine-fixture "$evidence\engine-match.tsv" --season-fixture "$evidence\engine-season.tsv"
.\gradlew.bat :engine:test "-PreferenceFixture=$evidence\engine-match.tsv" "-PseasonReferenceFixture=$evidence\engine-season.tsv"
```

The playoff uses a mini-table containing only matches among the clubs tied
on points. It takes the highest two on head-to-head points, goal difference,
goals for, and club name, in that order. A constructed three-leader case runs
through the recovered DOS selection routine and compares the same fixture in
Kotlin. The Manager playoff controller (`0x210ba`) prepares computer finalists,
opens the managed turns away first when both finalists are human, and skips
the managed report when both finalists are CPU. A managed playoff shows the
title notice and report before the final menu. The notice renderer has a 5–4
penalties branch for a draw (`0x1fe81`), but stock **Risultato** first awards
the first finalist a goal when its simulation ends level (`0x21455`). The
Android direct-result path does the same without inventing a scorer or
advancing the simulation seed. The playoff remains outside the regular
results ledger.
**Classifica** returns to the final menu; **Menu principale** exits without
starting another season or writing a save. The final table preserves the DOS
display quirk from `0xdf00`: after a playoff the champion displays 35 games
and three extra points, while the other clubs display 33 games and three
fewer points. Win/draw/loss and goal totals stay those of the regular season.

**Prossima stagione** runs `0x16d74(1)` and `0x1b7e3`. A controlled DOS
invocation on the post-transfer rosters confirms that the calendar scores,
temporary player statuses, TV history, news and old market listings reset.
Manager registration, tactics, training, rosters (including World XI),
finances and the final rank used at the next opening carry over. The rebuilt
market consumes the continuation seed: with seed `2` and managed clubs
`1` and `12`, it places five CPU listings in slots `0`–`4`, a World XI
listing in slot `10`, emits three listing notices, and leaves seed
`3944212119`. The first hub for each manager rebuilds cash from the last
prior balance, transfer ledgers, interest and installment, without the prior
match's gate, bonus or TV income (`0xc9af`, round argument `-1`). The test
matches the DOS value `5772692307.692307` and saves at the first reopened hub,
then loads into a fresh engine and verifies the second manager's cash on arrival.
These checks use original-code invocations and headless flow tests, not
Android navigation or a visual replay of the DOS finale.

The separate V1 visual replay started normally and played all 34 matchdays
with Lazio. Juventus finished first with 72 points. The original **Albo
d'oro** opened the full final table via **Classifica**; **Ritorna** returned
to the finale, and **Prossima stagione** reopened the Lazio career against
Bari on matchday one. **Menu principale** was verified in a separate ending.

To reach a managed title tie, a copy of the matchday-34 DOS archive changed
only completed scores in its league ledger. The final league fixture and
playoff were then played in the unmodified executable, not inferred from
the headless engine. The playoff Hub retained **Giornata 34**, added
**Spareggio**, and disabled the four transfer and finance tiles. Lazio
beat Brescia 1–0; the red title notice appeared over the neutral-venue
report before the finale. The report in this run displayed the literal
goal row `1` with minute `1878`; this is an observed DOS display artifact,
not an engine event. The final table displayed Lazio with 35 games and
the other 17 clubs with 33. Capture hashes and observed display values
are in [the visual specification](manager-visual-spec.json); the original
screens and edited saves are kept locally outside the repository.

The pre-match lineup screen on the original **Risultato** path also appeared
in the playoff. The regular Brescia–Juventus comparison shows Mario Rigamonti
and the coaches Mircea Lucescu and Marcello Lippi. The playoff version also
shows the coaches rather than the manager profile names, and labels the venue
`Campo Neutral`; the report later reads `Campo neutro`. Both lineup comparisons
use the recorded display order of the XIs.

The live Android lineups use the 18 coach labels from `CAL94951.DBC`.
Player-name display corrects the seven misdecoded glyphs found in the
opening export without changing player identities or archive data.
The finale constructor at `0x207f2` reads the club's caption and its
upper and lower ribbon offsets from the same team record. The Android
vectors use those club colors and distinguish repeated narrow stripes
from two-band and solid ribbons. The shield is an independent drawing.
The two original `CAL94951.DGF` graphics are not packaged. A pinned
day-34 replay verifies the outright Juventus title on Android, final
standings and rollover. It uses a prepared archive, not a full Android
career. Milan is third in both captures; Lazio is second on Android
instead of Parma in the DOS reference.

The Brescia–Juventus Android report replay matches the DOS clubs, venue,
3–3 score, 23,270 paid tickets and both receipts. Its scorer names,
bookings and minutes are engine-generated and differ from the recorded
DOS match. The reports exercise distinct regular and neutral-venue
presentation without changing the match result.

The separate `playoff-penalties-controlled.png` capture shows the original
5–4 penalties dialog over a 0–0 Lazio–Brescia report. In an isolated DOSBox-X
run, the original game was started normally and loaded controlled slot 5.
Setting the original RNG to 1 for fixtures 297 and 306 yielded two 0–0
results. The debugger skipped only the playoff wrapper's increment at
`0x21455` and resumed at `0x21459`; no executable bytes or score words were
patched. The capture and its hash are tracked in the visual specification.
It verifies appearance, not reachability through stock **Risultato** or the
Android gameplay rule. The screenshot itself stays outside Git and the APK.

In a separate playoff replay, the DOS game saved from the pending
**Spareggio** Hub to slot 8. Loading that untouched archive later via
**Carica** opened **Albo d'oro** instead of restoring the pending match.
This is one observed DOS reload, not a general claim about every playoff
save. The current engine can restore a pending playoff, as noted below.

## Local career archive

The headless engine stores ten explicit championship slots. The native format
is versioned independently from the league inputs and match rules; it is not a
DOS `.LIGA` importer. Each record retains the managed turn's scores, seed,
rosters, positions, player statuses, manager profiles and each active tactic.
Version 2 added market, finance statements, and news. Version 3 added each
manager's training focus; versions 4 and 5 retain the archive listing's
saving manager and CPU selection inputs. Version 6 retains player skills.
Version 7 retains valuations, league listings, their best pending bids,
and market event types. Version 8 also retains the World XI player pool.
Version 9 retains physical market slots, television award history, and whether
the match settlement is still awaiting the next hub's cash reconciliation.
Version 10 distinguishes a prior-season settlement waiting for its manager's
first new-season hub from a current statement. A managed pending playoff can
also be saved and reopened, with finalists derived from the completed league
scores rather than recording a 307th regular result.
Older versions can still be read
by engines with the inputs they need. An occupied slot
requires explicit overwrite, saves replace the file atomically, and loading a
missing, damaged or incompatible slot does not modify it. Starting a new
career never reads an archive. The headless Manager flow keeps save and exit
confirmations separate from the hub, returns to the archive after saving, and
requires explicit load confirmation and acknowledgement. Cancel leaves the
previous setup or hub intact; leaving and reentering Manager opens blank setup.

Formation preflight presents a decision without simulating the match. The
managed result produces a report with the actual lineups, outcome and gate
when venue data is provided. Only continuing from that report steps the
computer fixtures and opens the next managed turn. The headless flow gives
an explicit lineup-defection acknowledgement when the next managed XI has
absences. Acknowledging it does not play a match or skip the later Gioca
preflight. The original trace displays the TV award notice before that
warning when an award is due. The Android archive dialogs use the same
explicit save and load flow; pre-match saves do not store finance drafts.

The later full-screen DOS replay distinguishes two **Gioca** checks.
Unavailable outfield starters show a **No / Sì** confirmation; **Sì**
excludes them from the match. An injured or suspended starting goalkeeper
instead gives a blocking **Ok** notice. In the Lazio career the original
blocked kickoff on matchdays 10 and 28, then allowed it after swapping that
keeper with an available reserve in **Formazione**. Android applies the
same block. It allows an unavailable starter to move to the bench in
exchange for a fit player, without clearing the absence or allowing an
unavailable player back into the XI. Goalkeeper and foreign-player limits
still apply to the resulting lineup.

The scorer selection still uses DOS positions 5–11 when at least one of
those starters is available. When the entire band is unavailable, the
Android engine prevents a result-simulation failure by using eligible
outfield starters in positions 2–4. If there is nobody eligible, it keeps
the score without inventing a scorer; bookings and injuries also stop when
no eligible player remains. This recovery case is not claimed as a verified
DOS result.

## Credit, market purchase, and separate managed turns

A second DOS playthrough starts at Brescia–Juventus. After the report and
**Continua** it reaches Torino–Inter, and then Inter–Roma on matchday 2.
The test uses the recorded scores to isolate career transitions from match
simulation. It compares all three fixture handoffs, the 200 million lire
credit, its change from one to three weeks, a 1.117 billion lire purchase
from Lazio, the buyer's cash/ledger and both teams' roster order, and the
next installment and post-match cash. Lazio's cash is unchanged by the transfer. The
transfer keeps the player's origin club and base position. The archive
round-trip retains the purchase restriction, market news, and weekly cash
statement, but not unplayed price or bonus drafts.

With `$evidence` set to the private directory of the recorded career saves:

```powershell
python tools\verify_manager_career.py --evidence $evidence --engine-fixture "$evidence\engine-career.tsv"
.\gradlew.bat :engine:test "-PcareerReferenceFixture=$evidence\engine-career.tsv"
```

The verifier exports numeric projections only. It also checks the 20 stock
market slots and exports the active listings and roster valuations. Lazio's
listing is removed after the recorded Inter purchase. League listings are
limited to one per selling club; listing a different player replaces the
entry and listing the same player removes it. In a separate engine scenario,
a below-ask bid survives a save and reload and can be refused or accepted.
Each completed matchday runs weekly availability changes, resolves outstanding
offers to computer sellers, expires and replaces CPU listings, runs CPU offers
to managed sellers, and maintains World XI, in that order. Empty slots stay
empty until filled; Comprare addresses a particular listing even when World XI
has multiple entries. Seeded isolated invocations of the original routines on
the post-purchase rosters check the listing positions and amounts, World XI
expiry and replenishment, accepted and rejected bids, human debits and credits,
injuries, news order, and the resulting seed. These comparisons do not infer
the seed of the live playthrough. News keeps insertion order up to the 79-record
cap and removes expired items at the matchday boundary.

The supplied original Vendere captures show the disabled Accetta/Rifiuta
controls and the visible asking-price arrows. Android verifies that these
buttons are inert with no offer, and separately opens the same prepared
Padova bid for Peruzzi twice through Carica. Refusing clears just the bid;
accepting removes the listing, transfers the player and credits Juventus
L. 2.488.000.000. The live Android enabled state has no equivalent original
Vendere capture in this review.

## Fresh setup, opponents, and a shared fixture

The fresh DOS career started with no results at the Bari–Lazio opener.
With both clubs managed, Lazio was first even when registered second.
**Avversario** hands the fixture to Bari without consuming RNG or recording
a score. Bari plays the one **Risultato** simulation. The same handoff was
observed with registration order reversed. Loading a save written during
Bari's turn lists Bari in the archive but returns to Lazio at the original
fixture. A save taken after Lazio handed over retains the submitted win
and draw bonuses. Explicitly editing prices on Bari's turn confirmed
59,000 spectators, 1.77 billion lire of ticket income and 45 million of
advertising income; the resulting Bari cash balance matches the engine.
The stock **Decisioni** controls change home ticket and advertising prices
in 5,000- and 500,000-lire steps. Win and draw bonuses are separate match
drafts, each using `operatingBase / 1000 + 200,000,000 / 17` per press.
The engine repeats the stock check before increasing the bonus; decreasing
clamps to zero. A new match draft starts at zero rather than carrying forward
the previous bonus. Lazio in both opening traces and Juventus in the two-manager
trace received an additional 850 million lire, but Bari and Inter did not.
The engine does not yet reproduce that eligibility or post it automatically.

Original CPU selection reproduces all 18 clubs' roster positions at the
first two managed hubs, including clubs whose fixtures are still pending
at the first hub. A separate matchday-2 comparison covers club 14's
unavailable-starter replacements. **Formazione** opens with no player
detail and separates starters, called-up reserves and non-called players;
the Juventus 11/14 swap changes the live groups and the moved player's
detail. **Avversari** opens on the home goalkeeper; selecting a row in
either XI changes the pitch markers without changing the lineup or starting
a match. The home coordinates rotate both axes on the 15 by 9 pitch,
while away coordinates are unchanged. The recorded Bari and Lazio XI
averages are 74 and 80. The engine retains player attributes across save
and load. A separate
fresh 34-round JVM run exercises generated CPU lineups and a midpoint
archive reload; it is not the fixed-lineup differential and does not
assert original outcomes with the fresh run's seed.

The fresh run loads the existing league data through `CareerOpeningLoader`.
The loader uses the 306 regular-season pairings but never imports scores or
active career status from that file. It restores base positions and opening
finances. The resulting fixtures, rosters (excluding display names), and
account balances are compared to the fresh DOS baseline before the run.
The opening market excludes human-controlled clubs before drawing one
sale chance per CPU club. It then uses the remaining market slots for
World XI candidates, without adding that roster to the league's
schedule, standings or setup choices. The league and World XI listings,
asking prices, and next gameplay seed are checked against two separately
seeded invocations of the original market routines at `0x1b7e3` and
`0x1b9a3` using the pinned opening rosters. These are isolated routine
comparisons, not a reconstruction of the live DOS launch seed. Fresh
setup, explicit save, exit, a new career with a different seed, and
explicit reload verify that opening listings and the saved seed are not
re-generated on load. The opening and weekly generation remain distinct rules.

The headless **Risultati** projection browses matchdays, orders rows by
home club and highlights the active manager's match. Only published rounds
show scores. The current and previous matchday views are compared.
The navigation handler at `0x16065` also allows browsing future rounds
without scores, stopping at round 1 and round 34 in either direction.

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
coordinates. The original positioning routine clamps both markers to
columns 0–14 and rows 0–8 and grows the selection zone to include a
marker dragged beyond it. Corner handles can resize that zone but cannot
exclude either marker. Cancelling inside the positioning view restores that
edit without discarding changes finished for other players. The bounds
come from the original positioning handlers and an isolated execution of
the normalization routine, not from assumptions about the pitch image.

The training controls clamp each area to 12–43 and prevent increases once
the combined focus reaches 75. At the default 25/25/25, one area must be
decreased before another can be raised. These are allocation controls: the
observed focus fields are read by the control and meter, not by the
result-only match routine. No unsupported weekly growth or match bonus
is applied.

To run both original-to-Kotlin comparisons, set `$reference` to the
pinned Manager reference directory and `$evidence` to the directory with
the private tactics fixtures. With both fixture properties supplied,
neither original comparison is skipped:

```powershell
python tools\verify_manager_reference.py --reference $reference --engine-fixture "$evidence\engine-match.tsv"
python tools\verify_manager_tactics.py --reference $reference --evidence $evidence --engine-fixture "$evidence\engine-tactic.tsv"
.\gradlew.bat :engine:test "-PreferenceFixture=$evidence\engine-match.tsv" "-PtacticReferenceFixture=$evidence\engine-tactic.tsv"
```

The editor offers all six stock presets in the original order; their
coordinates are compared to the reference tables. Passing `--preset-archive`
with the pinned `TACTIC.000` additionally verifies the saved `Tattica 3-4-3`
name and matrix.

The tactics verifier pins both tactic files and the three post-edit
career saves. It checks all matrix words, the owner and name, the
training values, and unchanged scheduled results. The Kotlin test
compares the editor's matrix and training transitions through fresh
career and tactic archive instances. The native tactic archive is
separate from championship slots, retains the saving manager and time,
and prompts before replacing an entry with the same name. Loading a tactic
changes its name and matrix, not the current manager's training. **Annulla**
restores the editor's entry matrix without rolling back training or prior
explicit archive writes. Neither archive imports the DOS file format.
This tests neither Android dialogs nor a training effect on results.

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
