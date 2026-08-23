package com.crystalox.arena.game;

import com.crystalox.arena.reward.RewardManager;
import com.crystalox.arena.scoreboard.ArenaScoreboard;
import com.crystalox.arena.util.Format;
import com.crystalox.arena.util.Message;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.DisplaySlot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ArenaManager {

    private final JavaPlugin plugin;
    private final Map<String, Arena> arenas = new LinkedHashMap<String, Arena>();
    private final Map<String, Integer> countdowns = new HashMap<String, Integer>();
    private final Map<UUID, Location> origins = new HashMap<UUID, Location>();
    private final ArenaScoreboard scoreboard;
    private BukkitTask tickTask;

    public ArenaManager(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
        scoreboard = new ArenaScoreboard(plugin);
        scoreboard.start();
        tickTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void reload() {
        arenas.clear();
        countdowns.clear();
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("arenas");
        if (sec == null) {
            return;
        }
        for (String id : sec.getKeys(false)) {
            try {
                GameType type = GameType.valueOf(sec.getString(id + ".game-type", "SPLEEF").toUpperCase());
                arenas.put(id.toLowerCase(), new Arena(id.toLowerCase(), type, sec.getConfigurationSection(id), this, plugin));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void saveAll() {
        for (Arena a : arenas.values()) {
            a.saveTo(plugin.getConfig().getConfigurationSection("arenas." + a.getId()));
        }
        plugin.saveConfig();
    }

    public Arena getArena(String id) {
        return arenas.get(id.toLowerCase());
    }

    public Collection<Arena> getAll() {
        return arenas.values();
    }

    public Arena getArenaByPlayer(UUID uuid) {
        for (Arena arena : arenas.values()) {
            if (arena.getPlayers().contains(uuid)) {
                return arena;
            }
        }
        return null;
    }

    public boolean isInsideArena(Location loc) {
        for (Arena arena : arenas.values()) {
            if (arena.isEnabled() && arena.contains(loc)) {
                return true;
            }
        }
        return false;
    }

    public int getCountdown(Arena a) {
        return countdowns.getOrDefault(a.getId(), 0);
    }

    public void createArena(String id, GameType type) {
        String key = id.toLowerCase();
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("arenas");
        s.set(key + ".game-type", type.name());
        s.set(key + ".world", "");
        s.set(key + ".lobby", new HashMap<String, Object>());
        s.set(key + ".spawns", new ArrayList<Map<String, Object>>());
        s.set(key + ".bounds.min", map(0, 64, 0));
        s.set(key + ".bounds.max", map(0, 64, 0));
        s.set(key + ".game", new HashMap<String, Object>());
        s.set(key + ".min-players", 2);
        s.set(key + ".max-players", 8);
        plugin.saveConfig();
        arenas.put(key, new Arena(key, type, s.getConfigurationSection(key), this, plugin));
    }

    public void deleteArena(String id) {
        String key = id.toLowerCase();
        Arena arena = arenas.remove(key);
        if (arena == null) {
            return;
        }
        countdowns.remove(key);
        plugin.getConfig().set("arenas." + key, null);
        plugin.saveConfig();
        for (UUID uuid : arena.getPlayers()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                restorePlayer(p);
            }
        }
        arena.getGame().onReset(arena);
    }

    public boolean join(Player player, Arena arena) {
        if (arena == null || !arena.isEnabled()) {
            return false;
        }
        if (getArenaByPlayer(player.getUniqueId()) != null) {
            player.sendMessage(Message.of(msgs(), "already-in-arena"));
            return false;
        }
        GameState state = arena.getState();
        if (state == GameState.IN_GAME || state == GameState.ENDING) {
            player.sendMessage(Message.of(msgs(), "arena-in-game").replace("%arena%", arena.getId()));
            return false;
        }
        if (arena.activeCount() >= arena.getMaxPlayers()) {
            player.sendMessage(Message.of(msgs(), "arena-full").replace("%arena%", arena.getId()));
            return false;
        }
        origins.put(player.getUniqueId(), player.getLocation());
        player.teleport(arena.getLobby());
        player.getInventory().clear();
        player.setGameMode(GameMode.ADVENTURE);
        arena.addPlayer(player);
        arena.getGame().onPlayerJoin(arena, player);
        if (arena.activeCount() >= arena.getMinPlayers() && state == GameState.WAITING) {
            countdowns.put(arena.getId(), plugin.getConfig().getInt("settings.countdown-seconds", 15));
            arena.setState(GameState.STARTING);
        }
        player.sendMessage(Message.of(msgs(), "arena-joined").replace("%arena%", arena.getId()));
        return true;
    }

    public void leave(Player player) {
        Arena arena = getArenaByPlayer(player.getUniqueId());
        if (arena == null) {
            player.sendMessage(Message.of(msgs(), "arena-not-in"));
            return;
        }
        boolean wasInGame = arena.getState() == GameState.IN_GAME;
        if (wasInGame && !arena.isSpectator(player)) {
            eliminate(arena, player, null);
        }
        arena.removePlayer(player);
        arena.getGame().onPlayerLeave(arena, player);
        restorePlayer(player);
        if (!wasInGame && arena.getState() != GameState.ENDING) {
            if (arena.activeCount() < arena.getMinPlayers()) {
                countdowns.remove(arena.getId());
                arena.setState(GameState.WAITING);
            }
            player.sendMessage(Message.of(msgs(), "arena-left").replace("%arena%", arena.getId()));
        }
    }

    private void restorePlayer(Player p) {
        p.getInventory().clear();
        p.setGameMode(GameMode.SURVIVAL);
        p.getScoreboard().clearSlot(DisplaySlot.SIDEBAR);
        Location origin = origins.remove(p.getUniqueId());
        p.teleport(origin != null ? origin : p.getWorld().getSpawnLocation());
    }

    public void eliminate(Arena arena, Player player, Player killer) {
        if (!arena.isPlayer(player)) {
            return;
        }
        arena.getGame().onEliminate(arena, player, killer);
        arena.addSpectator(player.getUniqueId());
        player.setGameMode(GameMode.SPECTATOR);
        player.sendMessage(Message.of(msgs(), "you-eliminated").replace("%arena%", arena.getId()));
        if (arena.activeCount() <= 1) {
            UUID winner = arena.activeCount() == 1 ? findActive(arena) : null;
            endGame(arena, winner);
        }
    }

    private UUID findActive(Arena arena) {
        for (UUID uuid : arena.getPlayers()) {
            if (!arena.getSpectators().contains(uuid)) {
                return uuid;
            }
        }
        return null;
    }

    public void startGame(Arena arena) {
        arena.setState(GameState.IN_GAME);
        countdowns.remove(arena.getId());
        arena.broadcast(Message.of(msgs(), "arena-start-now").replace("%arena%", arena.getId()));
        arena.getGame().onStart(arena);
    }

    public void endGame(Arena arena, UUID winner) {
        if (arena.getState() != GameState.IN_GAME) {
            return;
        }
        arena.setState(GameState.ENDING);
        arena.getGame().onEnd(arena);
        RewardManager rewardManager = new RewardManager(plugin);
        rewardManager.endGame(arena, winner);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (arena.getState() == GameState.ENDING) {
                resetArena(arena);
            }
        }, plugin.getConfig().getInt("settings.end-seconds", 10) * 20L);
    }

    public void resetArena(Arena arena) {
        List<UUID> copy = new ArrayList<UUID>(arena.getPlayers());
        Location lobby = arena.getLobby();
        arena.reset();
        for (UUID uuid : copy) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null) {
                continue;
            }
            Location target = lobby != null ? lobby : p.getWorld().getSpawnLocation();
            p.teleport(target);
            p.setGameMode(GameMode.ADVENTURE);
            p.getInventory().clear();
        }
    }

    public void forcestart(Arena arena) {
        if (arena.getState() == GameState.WAITING || arena.getState() == GameState.STARTING) {
            arena.setState(GameState.STARTING);
            countdowns.put(arena.getId(), 1);
        }
    }

    public void stop(Arena arena) {
        countdowns.remove(arena.getId());
        arena.broadcast(Message.of(msgs(), "arena-stopped").replace("%arena%", arena.getId()));
        resetArena(arena);
    }

    private void tick() {
        for (Arena a : arenas.values()) {
            switch (a.getState()) {
                case WAITING:
                    handleWaiting(a);
                    break;
                case STARTING:
                    handleStarting(a);
                    break;
                case IN_GAME:
                    a.getGame().onTick(a);
                    break;
                case ENDING:
                    break;
            }
        }
    }

    private void handleWaiting(Arena a) {
        if (a.activeCount() >= a.getMinPlayers() && a.activeCount() > 0) {
            countdowns.put(a.getId(), plugin.getConfig().getInt("settings.countdown-seconds", 15));
            a.setState(GameState.STARTING);
        }
    }

    private void handleStarting(Arena a) {
        int c = countdowns.getOrDefault(a.getId(), 0);
        if (c <= 1) {
            if (a.activeCount() >= a.getMinPlayers() && a.activeCount() > 0) {
                startGame(a);
            } else {
                countdowns.remove(a.getId());
                a.setState(GameState.WAITING);
            }
            return;
        }
        countdowns.put(a.getId(), c - 1);
        if (a.activeCount() < a.getMinPlayers()) {
            countdowns.remove(a.getId());
            a.setState(GameState.WAITING);
        } else {
            a.broadcast(Message.of(msgs(), "arena-starting").replace("%time%", Format.time(c - 1)));
        }
    }

    private Map<String, Object> map(int x, int y, int z) {
        Map<String, Object> m = new HashMap<String, Object>();
        m.put("x", x);
        m.put("y", y);
        m.put("z", z);
        return m;
    }

    private ConfigurationSection msgs() {
        return plugin.getConfig().getConfigurationSection("settings.messages");
    }
}

