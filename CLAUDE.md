# F0 — Claude notes

Racing simulator with an external-driver protocol: the server ticks a shared
world and polls registered drivers for each car's
inputs per tick.

Kotlin/JVM 21, Ktor 3, Exposed (Postgres), plain-HTML/JS static frontend.
Run with `./gradlew run` for local dev, or `docker compose up --build` for a
containerised stack (brings up Postgres + the app).

## Mental model

### Weekend → Phase → Tick

- `Weekend` (`game/weekend/Weekend.kt`) is the singleton session. Its `phases`
  list is **fixed length 6**: `PreSeason, FP1, FP2, Qualifying, Race, Podium`.
  `currentIndex` advances when `phase.isFinished` is true.
- Each phase declares `shouldUpdate` (whether `World.tick()` advances physics),
  `collisions` (car-on-car crashes repositioned to gravel or just flagged for a
  frame), `canPit`, `canRegister`, `canModifyCar`.
- Phase ids on the wire use `key`: `PRESEASON / FP1 / FP2 / Q / R / P`.
  Display names are strictly frontend concerns (`PHASE_LABELS` in the HTML).
- Game loop (`startGameLoop.kt`) runs at `GameConfig.TICK_MILLIS` pacing,
  driving `Weekend.tick()` → `pollDrivers()` → `World.tick()` (which calls
  `drive()`).

### Track + lanes

- `Track.loadZandvoort()` parses `src/main/resources/Zandvoort.csv`:
  **427 segments on each of 5 lanes** (`-2, -1, 0, 1, 2`). Every segment id
  exists on every lane — handy assumption, don't break it without updating
  lap-counting logic.
- Lane 0 = racing line. Lanes ±1 = inner / outer racing lanes. Lane -2 =
  gravel. Lane +2 = **pit lane** (also gravel outside `[PIT_EXIT_POSITION,
  PIT_EXIT_POSITION + PIT_EXIT_LENGTH]`).
- `Track.getSegmentAtDistance` is on the hot path (invoked per driver, per
  collision check, every tick); the Track caches per-lane sorted segments and
  binary-searches. Don't go back to `filter+sort` each call.
- `Track.convertPosition(fromLane, pos, toLane)` preserves segment id +
  progress-fraction across lanes. Fallback segment length is hardcoded 10 m
  for the **last** segment only; watch this if you see wrap-around jitter.

### DriveStats single source of truth

`(lane, position)` is canonical. `segment` and `positionInSegment` are
**extension properties** on `DriveStats` that read from `World.track` — do
not add them back as fields. Imports required at call sites:

```kotlin
import nl.johannisk.game.world.segment
import nl.johannisk.game.world.positionInSegment
```

Stun counters on `DriveStats` are **ints measured in ticks**:

- `crashed: Int` — set to ~1 s of ticks on a corner crash; always repositions
  the car to gravel. Decrements each tick, locks steering while > 0.
- `collided: Int` — set on car-on-car hits. When `phase.collisions == true`,
  behaves like `crashed` (full stun + gravel). When `collisions == false`
  (practice phases), set to `1` so the driver sees `collided > 0` for **one
  frame** and keeps moving; next tick the `tickStunAndMaybeSteer` else-branch
  clears it.

Stun ticks derived from `GameConfig.TICK_MILLIS` → `1000 / TICK_MILLIS`
(coerced at least to 1). Change the tick rate and recovery time in real
seconds stays stable.

### Game-step anatomy (`Driving.kt#drive`)

Orchestrates six named helpers per driver per tick:

1. `tickStunAndMaybeSteer` — decrements `crashed` / `collided`; applies steer
   when not locked; clears `collided` in the else branch.
2. `advance` — returns a `Movement(oldLane, oldPosition, oldSegment, oldSpeed,
   newSpeed, distance, newPosition, newSegment, laneLength)` **without
   mutating driveStats** (the real commit waits for the outcome).
3. `detectCollision` — nearest same-lane other car with `fwd ≤ distance +
   COLLISION_GAP_METERS` (5 m). Captures both "passed through" and "ended
   within the gap".
4. `collectSegments` — walks each crossed boundary (truncated at the
   collision). **Every** entered segment is added to the list, including the
   crash segment, so `lapStats.segmentSpeeds` never silently drops ids. The
   first over-corner-max entry becomes `cornerCrash`.
5. `resolveOutcome` + `placeOnGravel` — sets the right counter, possibly
   repositions: random ±2, avoids the whole pit-exit section plus a 100 m
   buffer on either side, backs off 7.5 m at a time while within 7.5 m of
   another car on that gravel lane.
6. `commit` + `recordSegmentEntries` — writes `(lane, position, speed)` to
   stats; records entries only if the landing ended up **strictly ahead** of
   `oldPosition` (wrap-aware).

A lap counts when crossing segment 0 with `lapStats.segmentSpeeds.size ==
track.totalSegments` (all 427 ids present since the last segment-0 crossing).
Crossing segment 0 **always resets** lapStats whether the lap counted or not.
Because of this, a driver who crashes mid-lap needs to accumulate every
remaining segment id before reaching segment 0 again for the next lap to
count. On gravel (capped ~30 km/h) this is slow; a driver that returns to a
racing lane can still complete the lap.

### Driver protocol

- `POST {driverHost}/drive` with a `DriverView` — server-side definition is
  `game/presentation/DriverView.kt`, client-side mirror in
  `dummydrivers/DriverView.kt` (the two must stay byte-identical for
  kotlinx-serialization).
- `DriverView.segments`: `Map<offsetFromCurrentSegment, Map<lane, Lane>>`,
  rotated so key `0` = current segment, keys `-10..+20` are window.
- `Lane.distance` is the **signed** along-track distance from the viewer to
  that segment's start, measured on the viewer's lane, wrapped to
  `[-halfLap, +halfLap]`. Negative = behind. At offset 0 it's `-(distance
  already travelled into our current segment)`.
- `DriverView.cars`: flat list of visible cars (`order, driverNumber,
  braking, speed, lane, distance`). `distance` is signed, lane-corrected via
  `track.convertPosition(other.lane, other.pos, viewer.lane)`.
- Server expects `DriverAction(pedal: Int, steer: Int, enterPit: Boolean)`;
  pit-lane drivers get polled at `/pit` with a `PitView`. `/heartbeat` is sent
  every tick the server is **not** polling the driver (phases with
  `shouldUpdate == false`), so clients can use its absence to trigger a
  recovery / reconnect flow when the server goes silent.
- Request timeout is `GameConfig.REQUEST_TIMEOUT_MILLIS`; if a driver times
  out the game loop keeps moving with their last inputs.

### Persistence

- Postgres, Exposed schemas in `db/Tables.kt`.
- `DriverRepository.upsertAll` writes a `List<DriverSnapshot>`; the persist
  worker drains `persistChannel` (CONFLATED — only the latest snapshot is kept
  in transit). The game loop fires a snapshot every tick; `Weekend.updateConfig`
  also pushes one after editing phase boundaries.
- **Migrations are manual.** `SchemaUtils.create` only creates missing tables,
  never alters existing columns. When you add a column or change a type, drop
  `pgdata/` or run an `ALTER TABLE` by hand. Known landmines:
  - `drive_crashed` / `drive_collided` are `integer`, not `bool`.
  - Schema evolution for per-driver phase stats happens via
    `PhaseStatsTable.deleteWhere` + upsert per snapshot (easier than upsert).

### REST surface

- `GET /api/status` — phase key + timing.
- `GET /api/standings` — current phase's standings.
- `GET /api/podium` — full podium + honorary mentions (top speed, best lap,
  most/fewest crashes, most/fewest collisions). Only `finalized` when
  `Weekend.current is Podium`.
- Admin, basic auth: `GET /api/drivers`, `DELETE /api/drivers/{name}`,
  `GET/PUT /api/weekend/config`, `GET /track/zandvoort.csv`.

### Frontend

- Plain HTML + JS, polls REST. No build step.
- `track-viewer.html` — live race overlay. Has a `PHASE_LABELS` map for
  key→display-name.
- `podium.html` — final results + mention cards.
- `weekend-config.html` — admin edits phase timings. Sends ISO-8601 instants
  (kotlinx-serialization format) in a `WeekendConfigRequest`.

## Gotchas

- **`Track.getSegmentAtDistance` is hot**; keep the cache invariants. When
  `position` is literally at a segment boundary, `findLast { distance <= x }`
  returns the later segment — be careful comparing at exact boundaries.
- **Order matters in `Driving.kt`**: steering happens in `tickStunAndMaybeSteer`
  (pre-advance), `stats.position` updates via `convertPosition`. `advance`
  captures `oldPosition` / `oldSegment` after the steer but before the forward
  motion, so collision detection sees the correct lane.
- Extension-property imports are easy to miss — adding usages of
  `stats.segment` / `stats.positionInSegment` requires `import
  nl.johannisk.game.world.segment` or `positionInSegment`.
- The `DriverView` wire contract is duplicated in `game/presentation` and
  `dummydrivers`. Changing one side without the other will break
  deserialization silently (coroutine swallows the exception; driver just
  appears timed-out). Always update both.
- `persistChannel` is conflated — if you care about a specific snapshot being
  persisted (e.g. after `updateConfig`), send it and assume it may be
  overwritten by the next tick if the worker is slow. Don't rely on exactly-N
  persists.
- The dummy-driver `PerfectLapAI` models the physics independently from the
  server; if you change physics constants (`DOWNFORCE_COEFFICIENT`,
  `LATERAL_FRICTION_*`, etc.) the planner pulls them via `CarPhysics`
  companion consts, **but** `DOWNFORCE_COEFFICIENT` is defined twice (once
  there, once locally in `PerfectLapAI`). Keep them in sync.
- The tick rate knob is `GameConfig.TICK_SECONDS` (with derived
  `TICK_MILLIS`). Changing it scales: game-loop pacing, the physics
  integrator's Δt in `CarPhysics`, the speed→distance conversion in
  `Driving.kt`, the stun-ticks constant, `PerfectLapAI.SEARCH_DEPTH`
  (computed from `PREDICTION_WINDOW_SECONDS / TICK_SECONDS`), and the
  `DriverView.crossingTime` fraction. Anything new that deals in ticks should
  also read from `GameConfig`.

## Where to look first

| You want to … | File |
|---|---|
| Change game-tick rate | `game/GameConfig.kt` |
| Add / change a phase | `game/weekend/phases/Phase.kt` + `Weekend.kt` |
| Change physics | `game/physics/CarPhysics.kt` (keep `dummydrivers/PerfectLapAI` in sync) |
| Tweak crash / collision semantics | `game/Driving.kt` (constants at the top) |
| Change the driver protocol | `game/presentation/DriverView.kt` + `dummydrivers/DriverView.kt` |
| Add a REST endpoint | `Routing.kt` + a response data class in `rest/` |
| Add persisted state | `db/Tables.kt` + `db/DriverRepository.kt` (and write a manual migration) |
| Add a podium mention | `rest/PodiumResponse.kt` + render it in `static/podium.html` |
