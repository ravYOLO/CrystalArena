package com.crystalox.arena.stats;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class StatsManager {

    private final JavaPlugin plugin;
    private final File dbFile;
    private final ConcurrentHashMap<UUID, int[]> cache = new ConcurrentHashMap<UUID, int[]>();

    public StatsManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.dbFile = new File(plugin.getDataFolder(), "stats.db");
    }

    public int getWins(UUID u) {
        return load(u)[0];
    }

    public int getGames(UUID u) {
        return load(u)[1];
    }

    public void addWin(UUID u) {
        int[] value = load(u);
        value[0]++;
        value[1]++;
        saveAsync(u);
    }

    public void addGame(UUID u) {
        int[] value = load(u);
        value[1]++;
        saveAsync(u);
    }

    public void saveAll() {
        for (UUID u : cache.keySet()) {
            saveAsync(u);
        }
    }

    private synchronized Connection conn() throws Exception {
        Connection connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
        try (PreparedStatement ps = connection.prepareStatement("CREATE TABLE IF NOT EXISTS stats(uuid TEXT PRIMARY KEY, wins INT, games INT)")) {
            ps.executeUpdate();
        }
        return connection;
    }

    private int[] load(UUID u) {
        int[] cached = cache.get(u);
        if (cached != null) {
            return cached;
        }
        int[] value = new int[]{0, 0};
        try (Connection c = conn(); PreparedStatement ps = c.prepareStatement("SELECT wins, games FROM stats WHERE uuid=?")) {
            ps.setString(1, u.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    value[0] = rs.getInt("wins");
                    value[1] = rs.getInt("games");
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning(e.getMessage());
        }
        cache.put(u, value);
        return value;
    }

    private void saveAsync(final UUID u) {
        final int[] value = cache.get(u);
        if (value == null) {
            return;
        }
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try (Connection c = conn(); PreparedStatement ps = c.prepareStatement("INSERT INTO stats(uuid,wins,games) VALUES(?,?,?) ON CONFLICT(uuid) DO UPDATE SET wins=excluded.wins, games=excluded.games")) {
                ps.setString(1, u.toString());
                ps.setInt(2, value[0]);
                ps.setInt(3, value[1]);
                ps.executeUpdate();
            } catch (Exception e) {
                plugin.getLogger().warning(e.getMessage());
            }
        });
    }
}
