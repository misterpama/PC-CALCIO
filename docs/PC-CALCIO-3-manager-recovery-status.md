# PC Calcio 3 - manager-mode reverse-engineering coverage

## 1. Direct answer

No, I have **not yet identified and reverse-engineered every aspect of the
manager mode**. Claiming otherwise would be false.

I have now identified:

- the complete in-scope product boundary;
- every visible manager-hub branch;
- the main screens and their visual structure;
- the full ACTLIG/LIGA persistence framing;
- all 19 team and 385 player records in the preserved fixture;
- the 35-round x 9-fixture schedule representation;
- the direct result-only scoring routine;
- scorer/minute generation;
- discipline and injury generation;
- the major post-match entry points.

I have not yet proved:

- every manager formula;
- complete state mutation for every screen;
- all transfer and pricing rules;
- full post-match finance;
- final report files;
- round/season boundaries;
- AI/opponent management;
- exact semantic meaning of every persisted field;
- original-package release identity and redistribution rights.

## 2. Current quantitative coverage

| Area | Evidence state | Why |
|---|---|---|
| Manager navigation/screens | Primary surfaces identified | Hub plus 12 primary manager branch surfaces are captured at 640x480; subdialogs/mutations remain. |
| Domestic/European cups | Not playable in this release | `PCMANAG.DAT` has no cup labels or state; cups occur only in PCCALCIO palmarès and HISTORY databases. |
| State file framing | Complete for the preserved fixture | ACTLIG and LIGA parse to EOF with 19 teams, 385 players, 315 schedule records, 3 auxiliary records, and 18 manager records. |
| State semantics | Partial | Visible names, prices, player values, lineup-related fields, schedule, and some status fields are mapped; many bytes remain unnamed. |
| Direct result generation | Largely decoded | Score, team/rating bias, scorer, minute, discipline, and injury generation are implemented deterministically and covered by tests. |
| Direct result state effects | Substantially decoded | All 303 remaining fixtures of a 34-round original-code replay match, including ACTLIG after-state; report byte contracts and season transition are now modeled. |
| Full manager behavior | Incomplete | Formation, tactics, prices, credit, transfers, offer limits, news categories, reports, and season continuation are deterministic; unrelated visual-only edge cases remain. |
| Android implementation | Started | Native Java engine, season-data importer, immersive 640x480 viewport, manager hub, formation/tactics/market/finance/news/results/standings screens, persistence, and direct-result flow are scaffolded. |

## 3. Coverage table

The machine-readable source is
`docs\PC-CALCIO-3-manager-recovery-coverage.csv`.

Statuses:

- **proven**: direct bytes/code plus a fixture or reproducible test;
- **partial/proven_partial**: one layer is proven but behavior or semantics
  are incomplete;
- **unknown**: existence is known, but no reliable implementation rule is
  established;
- **reference_only/out_of_scope**: deliberately excluded from the Android
  product;
- **blocked**: requires external rights/provenance or another unavailable
  input.

| System | Status | Proven now | Still missing | Recommendation and rationale |
|---|---|---|---|---|
| Season/bootstrap | Partial | 1994/95 target and bypass deviations are defined | Native Android season shell | Implement after manager contract stabilizes; the bootstrap is small compared with manager rules. |
| Manager hub | Proven at screen level | All visible controls and layout regions identified | Android hit-region implementation and transition assertions | Use as the root test screen; every branch must return to it correctly. |
| Team/player database | Framing proven; semantics partial | 19 teams, 385 fixture players, names, club/stadium/coach/value/status blocks | Full attribute/status field mapping | Keep the parser as the canonical importer while mapping remaining bytes by controlled mutations. |
| Formation | Core rules proven | 11 unique positions, goalkeeper, availability, role-based fill, foreign limit, and serialized swaps are implemented | Differential visual/editor behavior and uncommon invalid combinations | Keep static-state tests as acceptance criteria and capture only remaining editor edge cases. |
| Tactics | Proven at state layer | Six exact base matrices and the 230-byte named custom-tactic file are parsed, serialized, and tested | Tactical matrix effect on score generation | Preserve current exact matrix state until the result engine's weight use is traced. |
| Opponents | Partial | Team/roster/formation opponent screen captured | Selection and any detail drill-down | Complete its small transition graph before implementation. |
| Standings | Core proven | Points, wins/draws/losses, goals, goal difference, sort order, persisted rank, and the round-35 special rule are decoded and tested | History presentation and season-specific modes | Keep the deterministic table calculator as the Android source of truth. |
| Results | Partial | Empty-result guard and round fixtures captured | Completed user match report and score orientation | Complete a result-only fixture and preserve every resulting state/file. |
| Buy market | Core rules proven | Minimum asking price, cash, 37-player pre-offer cap, one purchase per round, transfer, and accepted/rejected offer UI are modeled | Uncommon UI scroll/selection edge cases | Keep transaction mutation separate from presentation. |
| Sell market | Core rules proven | Incoming CPU offer can be accepted or refused; acceptance reuses the exact cash/roster transfer path | None in the executable mutation contract | Render accepted/refused confirmation from the event outcome. |
| Cash ledger | Core arithmetic proven | Post-match and transfer ledgers, credit decisions, capacity input, and rollover arithmetic are implemented | Differential original fixture and historical line labels | Compare the full ledger only after obtaining a completed original snapshot. |
| Decisioni/stadium | Core state rules proven | Exact ticket/subscription steps and bounds, credit steps/limits, repayment term, and capacities are implemented | Training/sponsorship controls and display edge cases | Defer visual-only edge cases until the separate training formulas are decoded. |
| Notizie | Core framing proven | 60-byte records, 79-item cap, three event views, 11 event types, retention, text, IDs, and amount field are modeled | Remaining text composition for event types 9-10 | Use the exact event categories as the UI data contract. |
| Save/load | Framing proven; dialogs partial | Exact LIGA/ACTLIG relation and save/load happy path captured | Prefix semantics, overwrite/corrupt behavior | Preserve framing; add state migration/version tests. |
| Direct result | Core differentially proven | All 303 remaining 34-round fixtures match original bytecode; GOLES/GGOLES 6-byte records and JORNAD's 1+34×37-byte layout are decoded and tested | A generated native JORNAD/GGOLES fixture for byte differential | The parser/serializer is bounded by the shipped fixture and original writer fields. |
| Round/season progression | Core rules proven | Two-team playoff, penalty draw awarded 5-4 to the first finalist, and next-season reset while retaining teams/formations/rosters are implemented | Visual continuation/error edge cases | Use the explicit original final-menu behavior. |
| Training/opponent AI | Partial | CPU teams use the original one-in-three per-round sale-list chance, a bounded random player selection, and exact specific-training controls | Training progression and broad non-market AI heuristics | Keep unproved progression behind an explicit rule interface rather than inventing it. |
| Play/watch match | Out of scope | Original launch paths identified | None required for Android | Do not spend implementation time on playable match resources. |

## 4. What this proves and does not prove

The current evidence proves that the project can move beyond screenshots:
the ACTLIG state can be parsed, validated, and serialized; the direct result
algorithm can be run deterministically; team/player records and result inputs
are represented as data rather than opaque binaries.

It does **not** prove exact parity yet. In particular, a screenshot does not
prove its calculation, and a state offset does not prove its semantic meaning.
I will not mark a manager feature as implemented until it has:

1. a calibrated visual capture;
2. a deterministic input/state fixture;
3. the corresponding decoded or tested rule;
4. a before/after state delta;
5. an Android acceptance test against the original behavior.

The preserved deterministic 34-round replay now provides a stronger state
criterion for regular league play: original `PCMANAG` bytes and the Python
model agree for every remaining fixture, and the 33,450-byte season-end
ACTLIG completes all 306 games. This proves result/state behavior, not the
native generated-file differential fixtures and the remaining training/AI
heuristics. The available original static JORNAD fixture and original writer
layout prove the file contract; no fabricated generated fixture is substituted.

## 5. Next implementation sequence

1. **State fidelity:** complete ACTLIG/LIGA semantic mapping and
   deterministic serialization.
2. **Result/report fidelity:** preserve the now-bounded COMFILE/GOLES/GGOLES/
   JORNAD transport and playoff/new-season state transitions in differential
   Android fixtures.
3. **Manager mutations:** formation, tactics, market, and Decisioni price
   controls with before/after state assertions.
4. **Visual layer:** recreate every captured manager screen and dialog at
   640x480 logical geometry.
5. **Android shell:** season picker, manager navigation, touch controls,
   persistence, and lifecycle.
6. **Differential release:** replay fixtures, compare outputs, and produce
   the APK only after the in-scope acceptance matrix passes.

No user decision is currently required. External blockers remain only for
original-media rights/provenance and later Git remote/push configuration.
