# CrystalArena — Mini-Game Framework for Paper 1.16.5+

CrystalArena is a config-driven mini-game framework for Paper servers. The engine itself is game-agnostic: every game is implemented as a set of hooks into a lifecycle handled entirely by the core, so a new game is nothing more than one class and one enum entry. Two games ship out of the box — **Spleef** and **TNT Tag** — both fully configured from `config.yml`, with no code changes required to add new arenas, signs, or reward amounts. Built as a portfolio showpiece for the CrystalOx server network: clean package layering, no hardcoded user-facing strings, and every message, timer, and reward value configurable.

---

## Features

- **Game state machine** — every arena moves through `WAITING -> STARTING -> IN_GAME -> ENDING` with automatic transitions, countdown cancellation when the lobby drops below the minimum, and scheduled reset after the game ends.
- **Auto countdown** — configurable start delay (`countdown-seconds`); a countdown begins as soon as the minimum player count is reached and is announced to the lobby every second.
- **Spectator system** — eliminated players are switched to spectator mode, teleported back to the lobby on respawn, and never counted as active players.
- **Live scoreboard** — a per-player sidebar (objective `crystalarena`) showing arena id, state, player count, countdown, and players remaining; refreshed on a 10-tick timer.
- **Arena selector GUI** — running `/arena` opens a state-aware inventory: green emeralds for waiting arenas, gold ingots for starting, red panes for in-game, gray panes for ending. Click to join.
- **Join signs** — any sign with `[Arena]` on the first line and an arena id on the second becomes a one-click join sign.
- **SQLite statistics** — per-player wins/games persisted to `stats.db` through an async, cached, upsert-based storage layer.
- **EconomyPlus rewards** — winners and losers receive coins through a reflection-based bridge (`win-money` / `lose-money`), with a graceful message when the economy plugin is absent.
- **Arena protection** — block breaking/placing, item drops, bucket usage, and all damage involving arena players are gated by arena state, game type, and spectator status; building inside an arena region is blocked even outside games.
- **Config-driven arenas** — arenas are created in-game via commands, persisted to `config.yml`, and reloaded without a server restart.
- **Full tab completion** — subcommands, arena ids, and game types are all tab-completed.

---

## Architecture

All code lives under `com.crystalox.arena`:

```
com.crystalox.arena
├── ArenaPlugin.java          # plugin entry point, service wiring
├── game/                     # engine core
│   ├── Arena.java            # arena state, players, spawns, bounds
│   ├── ArenaManager.java     # tick loop, lifecycle, persistence
│   ├── Game.java             # game hook interface
│   ├── GameState.java        # WAITING / STARTING / IN_GAME / ENDING
│   └── GameType.java         # SPLEEF / TNT_TAG factory
├── games/
│   ├── spleef/SpleefGame.java
│   └── tnttag/TntTagGame.java
├── command/ArenaCommand.java # executor + tab completer
├── listener/GameListener.java# signs, protection, damage, death
├── gui/ArenaGui.java         # arena selector inventory
├── scoreboard/ArenaScoreboard.java
├── reward/RewardManager.java # win/lose payouts
├── economy/EconomyBridge.java# reflection bridge to EconomyPlus
├── stats/StatsManager.java   # SQLite persistence
└── util/                     # Message (color codes), Format (time)
```

### Arena

An `Arena` is a thin wrapper over one section of `config.yml`: it loads its world, lobby, spawn points, bounding box, min/max players, and a `game` section that the concrete game implementation reads its own options from. It owns the player and spectator sets, tracks its `GameState`, and delegates every lifecycle event to its `Game` instance:

```java
arena.getGame().onStart(arena);       // called when the countdown finishes
arena.getGame().onTick(arena);        // called every second while IN_GAME
arena.getGame().onPlayerJoin(arena, player);
arena.getGame().onPlayerLeave(arena, player);
arena.getGame().onEliminate(arena, player, killer);
arena.getGame().onBlockBreak(arena, player, block);  // default no-op
arena.getGame().onEnd(arena);
arena.getGame().onReset(arena);       // restore blocks, clear state
```

### ArenaManager tick loop

`ArenaManager` owns all arenas and drives the engine with a single repeating server task (one tick per second). Each tick dispatches by state — waiting arenas start a countdown when full, starting arenas count down and announce, and in-game arenas forward the tick to the game itself:

```java
switch (a.getState()) {
    case WAITING:  handleWaiting(a);  break;
    case STARTING: handleStarting(a); break;
    case IN_GAME:  a.getGame().onTick(a); break;
    case ENDING:   break;
}
```

The manager also centralizes join/leave/eliminate/start/end/reset flows, so games never touch the scheduler, the config, or player inventory directly — they only react to hooks.

### The Game contract

A game is a single implementation of the `Game` interface — nothing more:

```java
public interface Game {
    String getName();
    void onStart(Arena arena);
    void onTick(Arena arena);
    void onPlayerJoin(Arena arena, Player player);
    void onPlayerLeave(Arena arena, Player player);
    void onEliminate(Arena arena, Player player, Player killer);
    default void onBlockBreak(Arena arena, Player player, Block block) {}
    void onEnd(Arena arena);
    void onReset(Arena arena);
}
```

Games read their own options from `arena.getGameSection()` (e.g. `floor-y`, `regen-seconds`, `tag-seconds`), so no two games need the same config shape.

### GameType factory

The engine instantiates games through a `GameType` enum factory, which also defines the set of valid game ids for the `create` command:

```java
public enum GameType {
    SPLEEF,
    TNT_TAG;

    public Game createGame() {
        switch (this) {
            case SPLEEF:  return new SpleefGame();
            case TNT_TAG: return new TntTagGame();
            default:      return null;
        }
    }
}
```

**Adding a new game is two steps:** implement `Game` in a new package under `games/`, then add one constant to `GameType` that returns it. The command layer, tab completion, GUI icons, config template, and protection rules pick it up automatically.

---

## Included Games

### Spleef (`spleef`)

- **Floor capture** — on start, every non-air block at `floor-y` inside the arena bounds is snapshotted and becomes breakable.
- **Elimination** — any player falling below `floor-y - 4` is eliminated and becomes a spectator; the fall is broadcast.
- **Floor regen** — broken blocks turn to air and restore to their original block data after `regen-seconds`.
- **Gear** — every player receives a diamond shovel and is teleported to a random spawn.
- **Reset** — on arena reset the captured floor is restored block-by-block from the snapshot.

Config keys (under `arenas.<id>.game`):

| Key | Default | Meaning |
|---|---|---|
| `floor-y` | `64` | Y level of the playable floor, captured from `bounds` on start |
| `regen-seconds` | `3` | Seconds after which a broken floor block regenerates |

### TNT Tag (`tnttag`)

- **Tagger selection** — a random player becomes "IT" at start; the tagger wears a TNT as a helmet.
- **Action bar timer** — the tagger sees a live countdown on the action bar (`tag-timer` message).
- **Tag transfer** — hitting another active player passes the TNT to them (`tryTag`); the new tagger is announced and the timer resets.
- **Elimination** — if the timer runs out, the tagger is struck by a lightning effect, eliminated, and the tag is re-picked among the remaining players.
- **End game** — when one active player remains, the arena ends with them as the winner.

Config keys (under `arenas.<id>.game`):

| Key | Default | Meaning |
|---|---|---|
| `tag-seconds` | `15` | Seconds the tagger has to pass on the tag before exploding |

---

## Commands

The main command is `/arena`. Running it with no arguments opens the **Arena Selector** GUI for players.

| Command | Description | Access |
|---|---|---|
| `/arena` | Open the arena selector GUI | Player |
| `/arena join <id>` | Join an arena by id | Player |
| `/arena leave` | Leave the arena you are currently in | Player |
| `/arena list` | List all arenas with state and player count | Player |
| `/arena create <id> <spleef\|tnttag>` | Create a new arena with a game type | Admin |
| `/arena delete <id>` | Delete an arena and return its players to spawn | Admin |
| `/arena setlobby <id>` | Set the lobby (waiting area) to your position | Admin |
| `/arena setspawn <id>` | Add your position as a game spawn point | Admin |
| `/arena setpos1 <id>` | Set the first corner of the arena bounds | Admin |
| `/arena setpos2 <id>` | Set the second corner of the arena bounds | Admin |
| `/arena setfloory <id>` | Set the Spleef floor Y level to your current Y | Admin |
| `/arena forcestart <id>` | Force-start a waiting arena | Admin |
| `/arena stop <id>` | Stop the game and reset the arena | Admin |
| `/arena reload` | Reload arenas from `config.yml` | Admin |

All subcommands, arena ids, and game types are tab-completed.

---

## Permissions

| Permission | Description | Default |
|---|---|---|
| `crystalox.arena.use` | Join, leave and list arenas; open the selector GUI | `true` |
| `crystalox.arena.admin` | All setup and management commands | `op` |

---

## Arena Setup Guide

1. **Create the arena** — `/arena create <id> <spleef|tnttag>`, for example `/arena create spleef1 spleef`. A default section is written to `config.yml`.
2. **Set the world** — open `config.yml` and set `arenas.<id>.world` to the name of the world containing the arena, then run `/arena reload`. (The world key is written as an empty string at creation and must be filled in before the arena is enabled.)
3. **Set the lobby** — stand where waiting players should teleport and run `/arena setlobby <id>`.
4. **Set spawn points** — stand on each spawn and run `/arena setspawn <id>`. Players are teleported to random spawns when the game starts. An arena requires at least one spawn to become enabled.
5. **Set the bounds** — `/arena setpos1 <id>` and `/arena setpos2 <id>` at two opposite corners of the play area. The bounds define the protected region and the Spleef floor capture area.
6. **Set the floor** — for Spleef, stand on the floor and run `/arena setfloory <id>`.
7. **Configure game options** — in `config.yml`, under `arenas.<id>.game`: `floor-y` and `regen-seconds` for Spleef, `tag-seconds` for TNT Tag. Then `/arena reload`.
8. **Place a join sign** — place any sign, set line 1 to `[Arena]` and line 2 to the arena id. Players join by clicking it.

---

## Configuration

The plugin ships with a fully documented `config.yml`. Global settings and every message key are defined in `settings`; arenas live under `arenas` and are managed through the commands above:

```yaml
settings:
  countdown-seconds: 15
  end-seconds: 10
  rewards:
    win-money: 100
    lose-money: 25
  messages:
    no-permission: '&cYou do not have permission.'
    arena-not-found: '&cArena &e%arena% &cnot found.'
    arena-full: '&cArena &e%arena% &cis full.'
    arena-in-game: '&cArena &e%arena% &cis already in game.'
    arena-joined: '&aYou joined arena &e%arena%&a.'
    arena-left: '&aYou left the arena.'
    arena-not-in: '&cYou are not in an arena.'
    arena-starting: '&aGame starts in &e%time%&a...'
    arena-start-now: '&6&lGO GO GO!'
    arena-waiting: '&7Waiting for more players (%players%/%max%)...'
    game-win: '&6&l%player% &awon the game!'
    game-lose: '&7Game over! Winner: &e%winner%'
    game-cancelled: '&7The game was cancelled.'
    you-won: '&aYou won! &e+%money% &acoins.'
    you-lost: '&7You lost... &e+%money% &acoins.'
    you-eliminated: '&cYou were eliminated!'
    eliminated-fall: '&7%player% &efell out!'
    eliminated-tag: '&7%player% &eblew up!'
    you-are-tag: '&c&lYou are IT!'
    tag-changed: '&7%player% &eis now IT!'
    tag-timer: '&c&lIT: &f%time%'
    usage: '&cUsage: /arena <join|leave|list|create|delete|setlobby|setspawn|setpos1|setpos2|setfloory|forcestart|stop|reload>'
    list-header: '&6&lArenas:'
    list-entry: '&7- &e%arena% &8[%state%] &7%players%/%max%'
    created: '&aArena &e%arena% &acreated.'
    deleted: '&aArena &e%arena% &adeleted.'
    saved: '&aSaved.'
    lobby-set: '&aLobby position set.'
    spawn-set: '&aSpawn &e%index% &aset.'
    pos1-set: '&aPosition 1 set.'
    pos2-set: '&aPosition 2 set.'
    floor-y-set: '&aFloor Y set to &e%y%&a.'
    forcestart: '&aGame started!'
    stop: '&aArena stopped and reset.'
    reloaded: '&aArenas reloaded.'
    sign-join: '&aClick to join &e%arena%'
    economy-missing: '&cEconomyPlus not found — reward skipped.'
arenas:
  # Created via: /arena create <id> <spleef|tnttag>
  # demo:
  #   game-type: SPLEEF
  #   world: world
  #   lobby: {x: 0, y: 70, z: 0, yaw: 0, pitch: 0}
  #   spawns: []
  #   bounds: {min: {x: -10, y: 60, z: -10}, max: {x: 10, y: 70, z: 10}}
  #   game:
  #     floor-y: 63
  #     regen-seconds: 3
  #   min-players: 2
  #   max-players: 8
```

All messages support Minecraft color codes (`&`-prefixed) and placeholders such as `%arena%`, `%player%`, `%time%`, `%money%`, `%players%`, `%max%`, and `%state%`. Missing keys fall back to a visible `<missing:key>` marker instead of crashing.

---

## SQLite Stats

`StatsManager` persists per-player statistics to `plugins/CrystalArena/stats.db`:

- **Schema** — a single table, created automatically on first connection:

```sql
CREATE TABLE IF NOT EXISTS stats(uuid TEXT PRIMARY KEY, wins INT, games INT)
```

- **Tracked data** — wins and total games per player (keyed by UUID).
- **Caching** — reads go through an in-memory `ConcurrentHashMap` cache, loaded lazily on first access.
- **Async writes** — saves run on the server's async scheduler as upserts (`ON CONFLICT(uuid) DO UPDATE ...`), so game ticks never block on disk I/O.
- **Shutdown flush** — the cache is flushed on plugin disable.

The manager exposes `getWins(UUID)`, `getGames(UUID)`, `addWin(UUID)`, and `addGame(UUID)` and is reachable via `ArenaPlugin.getStatsManager()`, ready for leaderboards or scoreboard hooks.

---

## Economy Integration

CrystalArena declares **EconomyPlus** as a soft dependency (`softdepend: [EconomyPlus]`) and never compiles against it. `EconomyBridge` resolves the economy at runtime via reflection:

- Locates the `EconomyPlus` plugin through the Bukkit plugin manager.
- Loads `com.crystalox.economy.api.EconomyPlusAPI` reflectively.
- Resolves the server's default currency via `getDefaultCurrency()`.
- Pays out with `deposit(UUID, String, double)`.

When a game ends, `RewardManager` grants `win-money` to the winner and `lose-money` to every surviving loser, announcing each payout with the `you-won` / `you-lost` messages. If EconomyPlus is missing or the call fails, the payout is skipped gracefully with the `economy-missing` message — the plugin itself keeps working.

---

## Dependencies & Build

**Requirements**

| Component | Version |
|---|---|
| Java | 8+ (compiled with `options.release = 8`) |
| Server | Paper 1.16.5+ (`api-version: '1.16'`) |
| Soft dependency | EconomyPlus (optional, for rewards) |

The project builds against the Paper API and shades the bundled `sqlite-jdbc` driver into the final jar, so no external dependencies are needed on the server.

**Building**

```bash
gradle build
```

The output jar is written to:

```
build/libs/CrystalArena-1.0.0.jar
```

Drop it into the server's `plugins/` folder and restart. All configuration is generated on first run.

---

## License

Released under the [MIT License](LICENSE). Copyright (c) 2026 CrystalOx Portfolio.
