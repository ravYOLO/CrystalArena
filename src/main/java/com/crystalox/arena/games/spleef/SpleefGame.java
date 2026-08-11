package com.crystalox.arena.games.spleef;

import com.crystalox.arena.game.Arena;
import com.crystalox.arena.util.Message;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class SpleefGame implements com.crystalox.arena.game.Game {

    private Map<Location, BlockData> floor = new LinkedHashMap<>();
    private int floorY;
    private int regenTicks;
    private JavaPlugin plugin;

    @Override
    public String getName() {
        return "spleef";
    }

    @Override
    public void onStart(Arena arena) {
        floor.clear();
        plugin = arena.getPlugin();
        ConfigurationSection g = arena.getGameSection();
        floorY = g.getInt("floor-y", 64);
        regenTicks = g.getInt("regen-seconds", 3) * 20;
        Location min = arena.getMin();
        Location max = arena.getMax();
        if (arena.getWorld() == null || min == null || max == null) {
            arena.getManager().stop(arena);
            return;
        }
        for (int x = min.getBlockX(); x <= max.getBlockX(); x++) {
            for (int z = min.getBlockZ(); z <= max.getBlockZ(); z++) {
                Block block = arena.getWorld().getBlockAt(x, floorY, z);
                if (!block.getType().equals(Material.AIR)) {
                    floor.put(block.getLocation(), block.getBlockData());
                }
            }
        }
        for (UUID u : arena.getPlayers()) {
            Player p = Bukkit.getPlayer(u);
            if (p == null || arena.isSpectator(p)) {
                continue;
            }
            p.teleport(arena.randomSpawn());
            p.getInventory().clear();
            p.getInventory().addItem(new ItemStack(Material.DIAMOND_SHOVEL, 1));
        }
    }

    @Override
    public void onTick(Arena arena) {
        for (UUID u : new ArrayList<>(arena.getPlayers())) {
            Player p = Bukkit.getPlayer(u);
            if (p == null || arena.isSpectator(p)) {
                continue;
            }
            if (p.getLocation().getY() < floorY - 4) {
                arena.eliminate(p, null);
                arena.broadcast(Message.of(msgs(arena), "eliminated-fall").replace("%player%", p.getName()));
            }
        }
    }

    @Override
    public void onPlayerJoin(Arena arena, Player player) {
    }

    @Override
    public void onPlayerLeave(Arena arena, Player player) {
    }

    @Override
    public void onEliminate(Arena arena, Player player, Player killer) {
    }

    @Override
    public void onBlockBreak(Arena arena, Player player, Block block) {
        if (floor.containsKey(block.getLocation())) {
            floor.remove(block.getLocation());
            final BlockData data = block.getBlockData();
            final Location loc = block.getLocation();
            block.setType(Material.AIR);
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                Block b = loc.getBlock();
                if (b.getType().equals(Material.AIR)) {
                    b.setBlockData(data);
                }
            }, regenTicks);
        }
    }

    @Override
    public void onEnd(Arena arena) {
    }

    @Override
    public void onReset(Arena arena) {
        for (Map.Entry<Location, BlockData> e : floor.entrySet()) {
            e.getKey().getBlock().setBlockData(e.getValue());
        }
        floor.clear();
        floorY = 0;
    }

    private static ConfigurationSection msgs(Arena arena) {
        return arena.getPlugin().getConfig().getConfigurationSection("settings.messages");
    }
}
