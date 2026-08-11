package com.crystalox.arena.game;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class Arena {

    private final String id;
    private final GameType type;
    private final Game game;
    private final World world;
    private final Location lobby;
    private final List<Location> spawns;
    private Location min;
    private Location max;
    private int minPlayers;
    private int maxPlayers;
    private final ConfigurationSection gameSection;
    private GameState state = GameState.WAITING;
    private final Set<UUID> players = ConcurrentHashMap.newKeySet();
    private final Set<UUID> spectators = ConcurrentHashMap.newKeySet();
    private final ArenaManager manager;
    private final JavaPlugin plugin;

    public Arena(String id, GameType type, ConfigurationSection section, ArenaManager manager, JavaPlugin plugin) {
        this.id = id;
        this.type = type;
        this.manager = manager;
        this.plugin = plugin;
        this.game = type.createGame();
        this.world = Bukkit.getWorld(section.getString("world"));
        this.lobby = readLocation(section.getConfigurationSection("lobby"), world);
        this.spawns = new ArrayList<Location>();
        loadSpawns(section);
        this.min = readLocation(section.getConfigurationSection("bounds.min"), world);
        this.max = readLocation(section.getConfigurationSection("bounds.max"), world);
        normalizeBounds();
        this.minPlayers = Math.max(1, section.getInt("min-players"));
        this.maxPlayers = Math.max(this.minPlayers, section.getInt("max-players"));
        this.gameSection = section.getConfigurationSection("game");
    }

    public String getId() {
        return id;
    }

    public GameType getType() {
        return type;
    }

    public Game getGame() {
        return game;
    }

    public World getWorld() {
        return world;
    }

    public Location getLobby() {
        return lobby;
    }

    public List<Location> getSpawns() {
        return spawns;
    }

    public Location getMin() {
        return min;
    }

    public Location getMax() {
        return max;
    }

    public int getMinPlayers() {
        return minPlayers;
    }

    public int getMaxPlayers() {
        return maxPlayers;
    }

    public ConfigurationSection getGameSection() {
        return gameSection;
    }

    public ArenaManager getManager() {
        return manager;
    }

    public JavaPlugin getPlugin() {
        return plugin;
    }

    public boolean isEnabled() {
        return world != null && !spawns.isEmpty();
    }

    public GameState getState() {
        return state;
    }

    public void setState(GameState s) {
        state = s;
    }

    private void normalizeBounds() {
        if (min == null || max == null) {
            return;
        }
        double x1 = Math.min(min.getX(), max.getX());
        double x2 = Math.max(min.getX(), max.getX());
        double z1 = Math.min(min.getZ(), max.getZ());
        double z2 = Math.max(min.getZ(), max.getZ());
        min.setX(x1);
        min.setZ(z1);
        max.setX(x2);
        max.setZ(z2);
    }

    public boolean isPlayer(Player p) {
        return players.contains(p.getUniqueId());
    }

    public boolean isSpectator(Player p) {
        return spectators.contains(p.getUniqueId());
    }

    public Set<UUID> getPlayers() {
        return players;
    }

    public Set<UUID> getSpectators() {
        return spectators;
    }

    public int activeCount() {
        int count = 0;
        for (UUID u : players) {
            if (!spectators.contains(u)) {
                count++;
            }
        }
        return count;
    }

    public void addPlayer(Player p) {
        players.add(p.getUniqueId());
    }

    public void removePlayer(Player p) {
        players.remove(p.getUniqueId());
        spectators.remove(p.getUniqueId());
    }

    public void addSpectator(UUID u) {
        spectators.add(u);
    }

    public boolean contains(Location loc) {
        if (!isEnabled() || loc == null || !loc.getWorld().equals(world) || min == null || max == null) {
            return false;
        }
        return loc.getX() >= min.getX() && loc.getX() <= max.getX()
                && loc.getZ() >= min.getZ() && loc.getZ() <= max.getZ();
    }

    public void broadcast(String msg) {
        for (UUID u : players) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) {
                p.sendMessage(msg);
            }
        }
    }

    public Location randomSpawn() {
        return spawns.get(new Random().nextInt(spawns.size()));
    }

    public void eliminate(Player player, Player killer) {
        manager.eliminate(this, player, killer);
    }

    public void reset() {
        game.onReset(this);
        players.clear();
        spectators.clear();
        state = GameState.WAITING;
    }

    public void saveTo(ConfigurationSection s) {
        s.set("game-type", type.name());
        s.set("world", world == null ? "" : world.getName());
        s.set("lobby", locationToMap(lobby));
        List<Map<String, Object>> spawnMaps = new ArrayList<Map<String, Object>>();
        for (Location loc : spawns) {
            spawnMaps.add(locationToMap(loc));
        }
        s.set("spawns", spawnMaps);
        if (min != null) {
            s.set("bounds.min", locationToMap(min));
        }
        if (max != null) {
            s.set("bounds.max", locationToMap(max));
        }
        s.set("min-players", minPlayers);
        s.set("max-players", maxPlayers);
    }

    private void loadSpawns(ConfigurationSection section) {
        List<?> list = section.getList("spawns", Collections.emptyList());
        for (Object o : list) {
            if (!(o instanceof Map)) {
                continue;
            }
            Map<String, Object> m = (Map<String, Object>) o;
            spawns.add(new Location(world,
                    asDouble(m.get("x")), asDouble(m.get("y")), asDouble(m.get("z")),
                    (float) asDouble(m.get("yaw")), (float) asDouble(m.get("pitch"))));
        }
    }

    private static Location readLocation(ConfigurationSection s, World world) {
        if (s == null) {
            return null;
        }
        return new Location(world,
                s.getDouble("x"), s.getDouble("y"), s.getDouble("z"),
                (float) s.getDouble("yaw"), (float) s.getDouble("pitch"));
    }

    private static Map<String, Object> locationToMap(Location loc) {
        Map<String, Object> map = new HashMap<String, Object>();
        map.put("x", loc.getX());
        map.put("y", loc.getY());
        map.put("z", loc.getZ());
        map.put("yaw", (double) loc.getYaw());
        map.put("pitch", (double) loc.getPitch());
        return map;
    }

    private static double asDouble(Object value) {
        return value instanceof Number ? ((Number) value).doubleValue() : 0.0;
    }
}
