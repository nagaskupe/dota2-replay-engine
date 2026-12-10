# Dota 2 Replay Engine

Turns a Dota 2 replay (`.dem`) into plain JSON files: who did what and when, plus
per-minute economy for all ten players. Built on [Clarity](https://github.com/skadistats/clarity).
No game memory access, no network calls.

## Build

Requires JDK 21.

```
./mvnw package dependency:copy-dependencies -DincludeScope=runtime
```

On Windows use `mvnw.cmd`.

## Run

```
java -cp "target/dota2-replay-engine-1.0.0.jar:target/dependency/*" dev.dotaanal.cli.Main <replay.dem> <out-dir>
```

On Windows the classpath separator is `;` instead of `:`. An optional third argument sets
the position sampling interval in seconds (default 1).

Exit code: `0` success, `1` wrong arguments, `2` the replay could not be read completely.

## Output

| File | Content |
|---|---|
| `events/<match>.events.jsonl` | One event per line: `position_sample`, `damage`, `death`, `ability`, `purchase` and others |
| `events/<match>.match.json` | Replay header, game clock calibration, player to hero mapping |
| `reports/<match>.timeline.json` | Game start, pauses, per-minute net worth, gold, XP, last hits, inventory, item uses |
| `reports/<match>.player_stats.json` | End of match result, duration and per-player totals |
| `reports/<match>.parse.diagnostics.txt` | What was and was not found in the replay |

## Good to know

- A value the replay does not confirm is written as `UNKNOWN` or `null`, never guessed as `0`.
- The set of events is stable between runs, but the order of events inside one game tick
  (and therefore `event_id`) can differ. Do not rely on either.
- Replays and the output files contain players' Steam IDs and nicknames. Treat them as personal data.
- A Dota 2 update can break replay reading until Clarity catches up.

Not affiliated with Valve. Dota 2 is a trademark of Valve Corporation.
