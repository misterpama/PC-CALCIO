# PC Calcio 3 - ACTLIG and LIGA state format

## 1. Confidence and purpose

This is the verified serialization layer of the manager state. It is not yet
a complete semantic schema.

The parser `parse_pc_actlig` in `tools\research_manifest.py` now consumes the
preserved 33,450-byte `ACTLIG.manager-handoff.dat` fixture without skips or
unparsed bytes. It reconstructs:

- the active schedule;
- 20 fixed profile/team-reference records;
- 19 serialized teams;
- all 385 team/world player records in the fixture;
- three post-team auxiliary records;
- 18 manager records.

`parse_pc_liga` additionally consumes the 21-byte archive-slot prefix and the
same ACTLIG payload. Synthetic framing tests and the real preserved fixture
validate the record sequence.

## 2. File relationship

| File | Bytes | Role |
|---|---:|---|
| `ACTLIG.DAT` | 33,450 | Active league/career state written at module handoff. |
| `TACTICS\LIGA.0` | 33,471 | 21-byte archive-slot prefix followed by the 33,450-byte saved state. |
| `TACTICS\tactic.NNN` | 230 | Standalone named custom tactic, for slot numbers 000-199. |

The `LIGA.0` payload differs from the preserved active `ACTLIG.DAT` at only
11 bytes. Those differences are from `0x80EB` through `0x80FF` at odd offsets
inside the payload. They occur in the final manager-record area and are
believed to be live handoff/current-round state, but no semantic field names
are assigned yet.

## 3. Verified ACTLIG envelope

### Header

| Offset | Size | Value |
|---:|---:|---|
| `0x0000` | 69 | `PC Calcio v1.0 Scudetto 94-95 - Copyright (c)1994 DINAMIC MULTIMEDIA\x00` |
| `0x0045` | 1 | header padding; fixture value `0x50` |
| `0x0046` | 4 | control bytes `[3, 0, 3, 3]` in the fixture |
| `0x004A` | 1,260 | 315 little-endian 32-bit schedule records |
| `0x0536` | 1,440 | 20 fixed 72-byte profile/reference records |
| `0x0AD6` | variable | 19 team blocks |
| variable | variable | list terminator, auxiliary records, manager records |

## 4. Schedule records

The 315 values are 35 rounds times 9 fixtures. Each 32-bit value is four
bytes:

```text
byte 0 = team A ID
byte 1 = team B ID
byte 2 = team A score/result byte
byte 3 = team B score/result byte
```

`0xFF` in either result byte means the fixture has not been played in that
snapshot.

The parser exposes this as `schedule_records`, including round, fixture,
team IDs, nullable scores, and `played`.

Examples from the active fixture:

```text
[15, 3, 0, 3]  # Bari / Lazio record with stored results
[16, 1, 0, 2]  # Brescia / Juventus record with stored results
[14,11, 2, 0]  # Fiorentina / Cagliari record with stored results
[ 0,10,FF,FF]  # Milan / Genoa, unplayed in the fixture
```

The score byte orientation is not yet mapped to the displayed home/away
ordering. Team ordering and played/unplayed state are verified; score-display
orientation remains to be proved against a completed result fixture.

## 5. Profile/reference records

There are exactly 20 records of 72 bytes beginning at `0x0536`.

Verified fields:

- `+0x30`: 16-bit team selector (`0`-`18`; `0xFFFF` is unused);
- each record is serialized exactly once.

The remaining bytes are retained as raw hex. Their semantics are not named
yet. These records are not length-prefixed profile-name strings; manager names
are serialized later in the file.

## 6. Team record

Each of the 19 team records begins with:

1. 16-bit marker `1`;
2. encrypted short team name;
3. encrypted stadium name;
4. encrypted coach name;
5. 16-bit selector;
6. encrypted uppercase abbreviation;
7. 326-byte fixed team block;
8. zero or more player records.

The 19th, `Estrellas Mundiales`, has a special verified prefix:

1. marker `1`;
2. encrypted team name;
3. six special bytes `01 99 01 99 ff 00`;
4. encrypted abbreviation;
5. 326-byte fixed block;
6. player records with an extra club-name string.

The 18 league teams and the world-stars list decode to:

```text
Milan       23 players
Juventus    20 players
Sampdoria   19 players
Lazio       20 players
Parma       20 players
Napoli      19 players
Roma        19 players
Torino      18 players
Foggia      20 players
Cremonese   20 players
Genoa       19 players
Cagliari    19 players
Inter       21 players
Reggiana    18 players
Fiorentina  19 players
Bari        18 players
Brescia     23 players
Padova      20 players
World XI    30 players
```

Total fixture player records: 385.

## 7. 326-byte team fixed block

This block is a serialization of selected fields from a 0x184-byte runtime
team structure, not a contiguous copy of that entire runtime structure.

| Block bytes | Runtime origin | Verified representation |
|---:|---|---|
| `0x000-0x0AF` | team `+0x40`, 11 x 16 bytes | 88 words; lineup/player-related matrix |
| `0x0B0-0x0C5` | team `+0x16A`, 11 x 2 bytes | 11 words; likely selected player/index slots |
| `0x0C6-0x0C7` | team `+0x180` | 16-bit season/control value |
| `0x0C8-0x0C9` | team `+0x182` | 16-bit season/control value |
| `0x0CA-0x0CB` | team `+0xF0` | 16-bit value |
| `0x0CC-0x0CD` | team `+0xF2` | 16-bit value |
| `0x0CE-0x0CF` | team `+0xF4` | 16-bit value |
| `0x0D0-0x0D1` | team `+0xF6` | 16-bit value |
| `0x0D2-0x101` | team `+0xF8` through `+0x128` | eight 64-bit doubles |
| `0x0CA-0x0CB` | team `+0x12` | separate 16-bit value serialized later |
| `0x106-0x109` | team `+0x160`, `+0x162` | two 16-bit values |
| `0x110-0x13F` | team `+0x130` through `+0x158` | six 64-bit doubles |
| `0x140-0x145` | team `+0x164`, `+0x166`, `+0x168` | three 16-bit values |

The parser retains all values without guessing a semantic name. It labels
them by original runtime offset (`team_0xf8`, `team_0x140`, etc.).

High-confidence financial interpretation:

- `team_0xf8`, `team_0x100`, `team_0x108`: the current fixture contains the
  same initial cash value, `23,197,000,000`, in all three for Milan.
- `team_0x140`: `25,000`, matching the visible ticket-pricing context.
- `team_0x128`: `1,000,000`.

The remaining values require controlled mutation to name them confidently.

## 8. Player record

Each ordinary team player record is:

1. 16-bit marker `2`;
2. encrypted surname;
3. encrypted full/display name;
4. 32-byte fixed player block.

World-XI players additionally carry an encrypted original club name between
the full name and fixed block.

The 32-byte fixed player block is parsed as:

| Fixed-block offset | Size | Verified representation |
|---:|---:|---|
| `0x00-0x0A` | 11 | byte/status fields |
| `0x0B-0x0E` | 4 | 32-bit field from runtime player `+0x1F` |
| `0x0F-0x16` | 8 | IEEE-754 double from runtime player `+0x17` |
| `0x17-0x1F` | 9 | byte attributes/status |

Milan's first player fixture proves:

```text
Rossi / Sebastiano ROSSI
player_0x17 = 5,529,000,000
attributes = 80, 80, 82, 83, 0, 0, 0, 0, 99
```

The double is likely contract/market value. The first five attribute bytes
include the visible ratings, but exact assignment of every byte is pending
mutation/fixture comparisons.

## 9. Post-team records

After the 19 team blocks:

1. 16-bit terminator `0`;
2. 16-bit auxiliary-record count (`3` in the fixture);
3. each auxiliary record:
   - encrypted name;
   - 4 bytes;
   - one 64-bit double;
4. 18 manager records:
   - encrypted name, including empty strings for unused slots;
   - 24 fixed bytes:
     - two 16-bit values;
     - ten 16-bit values.

The first manager name is `TEST`. The fixture's next 17 names are empty.
The 24-byte records currently have no semantic field names beyond retaining
each word.

## 10. LIGA prefix

The first 21 bytes of `LIGA.0` are:

```text
ea 07 0c 00 15 00 11 00 1b 00 1b 00 14 00 02 04 90 80 95 93 00
```

The parser retains:

- the raw 21-byte hex prefix;
- ten little-endian 16-bit values;
- the final prefix byte.

No semantic meaning is assigned yet. The prefix plus 33,450-byte ACTLIG
state parses without trailing bytes.

## 11. Unknowns requiring the next pass

- visible field-to-byte mapping inside the 88-word lineup matrix;
- exact player attribute/status byte mapping;
- score byte home/away orientation;
- historical labels for remaining team doubles;
- team-ticket and subscription UI step/limits;
- none for stadium capacity framing; see `parse_cal94951_stadiums`;
- profile/manager 24-byte fields;
- 21-byte LIGA prefix fields;
- auxiliary records;
- live-state 11-byte delta between saved LIGA and ACTLIG.

The framing and extraction are now complete enough to support deterministic
read, diff, and regression tests. The next work is controlled mutation of one
manager action at a time against the same baseline.

## 12. Direct-result application invariant

`apply_pc_result` deep-copies parsed state and applies a simulated fixture
without mutating its input. It synchronizes all three schedule
representations (`score_a`/`score_b`, `packed_hex`, and `global_dwords`) and
updates only the affected serialized player status bytes. The resulting state
must serialize to the original ACTLIG length and reparse with the same result
and incident fields.

Applying the ninth result in a regular-season round now advances the current
round and persists each league team's previous and new table position. The
standings calculation uses completed fixtures only. It awards three points
for a win and one for a draw, then sorts by points, goal difference, goals
scored, and team name.

The post-match finance path is implemented when the caller supplies the
runtime stadium capacity for each human-managed club. `ACTLIG` does not store
that capacity. The exact 18-team table is parsed from the season DBC by
`parse_cal94951_stadiums`: after each encrypted stadium name, the second
32-bit stadium-structure value is the runtime capacity. Applying a result
with finance fails explicitly when a managed club's capacity is absent. The
implemented arithmetic covers:

- ticket and subscription percentages, with the original price thresholds;
- gate and subscription revenue;
- the round-timed `850,000,000` adjustment;
- operating expense, result bonuses, credit interest, installment, and debt
  reduction;
- finance ledger rollover fields.

Recovered original capacities:

| Team | Stadium | Capacity |
|---|---|---:|
| Milan | Giuseppe Meazza | 85,847 |
| Juventus | Delle Alpi | 71,012 |
| Sampdoria | Luigi Ferraris | 43,868 |
| Lazio | Stadio Olimpico | 82,656 |
| Parma | Ennio Tardini | 29,048 |
| Napoli | San Paolo | 82,126 |
| Roma | Stadio Olimpico | 82,656 |
| Torino | Delle Alpi | 71,012 |
| Foggia | Pino Zaccheria | 26,000 |
| Cremonese | Giovanni Zini | 20,024 |
| Genoa | Luigi Ferraris | 43,868 |
| Cagliari | Comunale Santa Elia | 43,177 |
| Inter | Giuseppe Meazza | 85,847 |
| Reggiana | Mirabello | 15,455 |
| Fiorentina | Artemio Franchi | 47,495 |
| Bari | San Nicola | 59,000 |
| Brescia | Mario Rigamonti | 23,270 |
| Padova | Euganeo | 29,500 |

## 13. Manager mutation rules recovered

The state layer now includes deterministic mutations traced from
`PCMANAG.DAT`:

- formation initialization selects available players in positions 1-11,
  fills missing roles, uses a goalkeeper at position 1, and limits the
  starting foreign-player count to three;
- formation swaps preserve one player per position 1-11 and reject unavailable
  players, an out-of-position goalkeeper swap, and a fourth foreign starter;
- ticket prices use 15,000-45,000 in 5,000 steps;
- season-ticket prices use 1,000,000-4,000,000 in 500,000 steps;
- credit uses 100,000,000 steps, cannot exceed half the prior cash balance
  after outstanding credit, and repayment weeks range from 1 to
  `34 - current_round`;
- a successful player transfer removes and reindexes the seller list, appends
  to the buyer list, rejects a 39th player, and atomically updates human-team
  cash and the `team_0x148`/`team_0x158` ledgers;
- all six base tactics are exact 88-word matrices in the original UI order:
  `3-4-3`, `3-5-2`, `4-3-3`, `4-4-2`, `5-3-2`, `5-4-1`;
- a standalone custom tactic is 230 bytes: 24-byte XOR-`0x6A` name block,
  16-byte XOR-`0x6A` metadata block, 14 bytes of timestamp data, then
  11 slots of eight little-endian words (176 bytes);
- end-of-round injury and suspension recovery uses stored start round plus
  duration; five accumulated card units create one one-round suspension and
  subtract five from the counter;
- 34 regular rounds can lead to an explicit two-team championship playoff;
  a drawn playoff remains unresolved rather than inventing a penalty or
  carry-over result.

These are state/rule recoveries. The remaining unproved areas are opponent AI
selection heuristics, tactical matrix match effects, specific training
evolution effects, and the visual-only report/error edge cases.

The completed report boundary is now explicit:

- `GOLES.DAT` and `GGOLES.DAT` use the same sequence of 6-byte
  little-endian goal records: side, player ID, minute.
- `JORNAD1.DBC` is the preserved 34-round report seed: one leading byte,
  then 34 blocks of nine four-byte fixtures plus a one-byte marker. The
  first 33 markers are round numbers 1-33; the final marker is `99`.
- a news item is 60 bytes: one-based round byte, event type, team ID,
  related-team byte, 48-byte CP437 text field, and an IEEE-754 double.
  The original list holds at most 79 records.

The playoff tie branch is also recovered. If the two finalists finish the
playoff level, the displayed result is a 5-4 penalty win for the first
finalist (`0x1fe81` in `PCMANAG.DAT`). The final menu's **Prossima
stagione** description explicitly continues with the current teams and
formations. The state transition therefore retains team/player/tactic data,
clears all 315 results, clears temporary player injuries/cards, and resets the
round index to zero.

The computer sale-list policy is deterministic from the original `0x1b7e3`
routine: after clearing the 20-slot list, each non-human team receives one
one-in-three chance (`bounded random 0..2`) to select one player by a bounded
random roster index. The selection stores the player's current value as the
asking price. The pure implementation is `generate_pc_ai_sale_offers`; it
returns both the list and the updated random seed.

The specific-training controls are exact as implemented. No separate
player-growth or injury formula references the three focus words outside this
control/render path in the recovered module, so no unsupported weekly growth
rule is added.

The remaining report/error UI copy is now bounded:

- no completed result: `Errore`, followed by the warning that the selected
  result is unavailable and the request to use the keyboard;
- player sale warning: `Attenzione! Ci sono delle defezioni nell'undici
  titolare. Vuoi continuare?`;
- goal/report write failure: `PC Calcio - Goal`, `ERRORE !`, and the disk-space
  message;
- final season: `Classifica` and `Prossima stagione`, with the latter described
  as continuing with the current teams and formations.

## 14. Direct result-only simulation

The result-only routine is verified in `PCMANAG.DAT` at file offset
`0x16FBC`. It is the routine called by all original mode-2 branches and does
not enter `MANAGER.DAT`.

`simulate_pc_result` reproduces its deterministic score, scorer, discipline,
and injury generation for a parsed ACTLIG state and a caller-supplied
16/32-bit seed.

### Random source

```text
state = (state * 0x015A4E35 + 1) mod 2^32
random15 = (state >> 16) & 0x7fff
```

The original module seeds this generator from DOS date/time at startup, so
the exact original result is time-dependent. A pure deterministic seed is
the Android/testing boundary. It also makes replay, debugging, and save-file
reproduction possible.

### Base score

For each team:

```text
home base = (random % 3) / 2 + floor((random % 22) / 8)
away base = (random % 3) / 2 + floor((random % 18) / 8)
```

Then the routine applies:

- team-ID strength bias for gaps over 0, 5, 10, and 15;
- lineup aggregate-rating bias;
- further rating-gap thresholds at 10, 20, and 30.

The aggregate is verified as:

```text
sum(floor((attribute_0 + attribute_1 + attribute_2 + attribute_3) / 4))
```

for players whose lineup position is below 12 and availability byte is zero.

### Goal records

For each generated goal:

1. choose a random lineup position 5-11;
2. find the available player in that position;
3. advance the minute by:
   `floor(random15_range_60 / (score + 2)) + 5`;
4. append the goal event.

The pure simulation records player, side, position, and minute.

### Original-code differential oracle

`tools\original_pc_result_oracle.py` executes the original `PCMANAG.DAT`
mode-2 routine at file address `0x16FBC` in a 16-bit Unicorn process. DOS
runtime/random, arithmetic, player lookup, and event-output helpers are
represented at their call boundaries; all result and incident instructions are
the original executable bytes.

The preserved fixture, schedule index 3, seed `1234`, is an exact differential
case: score `5-2`, seven scorer identities/minutes, two discipline events,
zero injuries, and final RNG state all match the Python model.

The complete-round command refuses to synthesize a saved state on a mismatch.
The event-writer ABI, repeated discipline events, null player lookup, and
multiple injuries were all reproduced. The original executable and Python
model now match for all 303 remaining fixtures of the 34-round preserved
season, with seed `1234`.

The resulting deterministic season fixture is
`.analysis\original-season-seed-1234\ACTLIG.season-end.dat`. It is 33,450
bytes with SHA-256
`8302d9b33b6cc8ea8706da47f39c1d35510f8f6c76411ce94a564dbb26d79f66`.
All 306 fixtures are played, the round control is 34, and the recovered
champion is Milan with 61 points.

The differential replay exposed one original asymmetric behavior that differs
from the initial symmetric implementation: aggregate-rating score bonuses
favor the first/home team when it is stronger, while the equivalent
second/away-team branch is not reached in the DOS code. This is preserved as
the original home-field advantage (“13th man” / crowd effect), not labeled as
a confirmed bug. The original executable proves the behavior, but not the
developers' intent.

`GOLES.DAT` is decoded as a concatenation of 6-byte little-endian records:

```text
side: uint16 (0 = first/team A, 1 = second/team B)
player index: uint16
minute: uint16
```

`serialize_pc_goals` and `parse_pc_goals` round-trip this handoff. The file is
empty/removed by the original path when there are no goals. `COMFILE.DAT`,
`GGOLES.DAT`, and generated `JORNADn.DBC` remain pending original fixtures.

### Discipline generation

One routine generates:

- `random % 5` incidents;
- plus two extra incidents with a 1/20 probability;
- a random available player in lineup positions 1-11;
- one minute per increment;
- raw runtime codes `1`, `2`, or `3` in player field `+0x15`.

The observed state-processing code later interprets:

- code `1` as an increment to player field `+0x14`;
- code `2` as player-status field `+0x11 = 3`;
- code `3` as player-status field `+0x11 = 2`.

The status names are still pending differential validation, so the parser
retains raw codes and runtime field names.

### Injury generation

A second routine generates `0-4` injury events from four Bernoulli tests:

```text
1/7, 1/14, 1/21, 1/21
```

Within one routine call, a player already selected for an injury is unavailable
to the remaining injury selections.

For each event:

- select an available lineup player;
- set runtime `+0x11 = 1`;
- set runtime `+0x12` to the current round index;
- set runtime `+0x13` to a random duration from 1 through 6.

### Current boundary

The score, scorer, discipline, injury, and random-state generation is
implemented and deterministic. The remaining result-only work is:

- apply result records back into a copied ACTLIG state;
- reproduce all post-match finance/player-value adjustments;
- update standings and round progression;
- write goal/round files and return state.
