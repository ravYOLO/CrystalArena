package com.crystalox.arena.listener;

import com.crystalox.arena.ArenaPlugin;
import com.crystalox.arena.game.Arena;
import com.crystalox.arena.game.ArenaManager;
import com.crystalox.arena.game.GameState;
import com.crystalox.arena.game.GameType;
import com.crystalox.arena.games.tnttag.TntTagGame;
import com.crystalox.arena.util.Message;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;

public class GameListener implements Listener {

    private final JavaPlugin plugin;
    private final ArenaManager manager;

    public GameListener(JavaPlugin plugin) {
        this.plugin = plugin;
        this.manager = ArenaPlugin.getInstance().getArenaManager();
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getClickedBlock() != null && event.getClickedBlock().getState() instanceof Sign) {
            Sign sign = (Sign) event.getClickedBlock().getState();
            String[] lines = sign.getLines();
            if (lines[0] != null && ChatColor.stripColor(lines[0]).equalsIgnoreCase("[Arena]") && lines[1] != null) {
                Arena arena = manager.getArena(lines[1].trim());
                if (arena != null) {
                    manager.join(event.getPlayer(), arena);
                    event.setCancelled(true);
                    return;
                }
            }
        }
        Arena arena = manager.getArenaByPlayer(event.getPlayer().getUniqueId());
        if (arena == null) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        Arena arena = manager.getArenaByPlayer(player.getUniqueId());
        if (arena == null) {
            if (manager.isInsideArena(block.getLocation())) {
                event.setCancelled(true);
            }
            return;
        }
        if (arena.getState() != GameState.IN_GAME) {
            event.setCancelled(true);
            return;
        }
        event.setCancelled(true);
        if (arena.getType() == GameType.SPLEEF) {
            arena.getGame().onBlockBreak(arena, player, block);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Arena arena = manager.getArenaByPlayer(event.getPlayer().getUniqueId());
        if (arena != null || manager.isInsideArena(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player victim = (Player) event.getEntity();
        if (!(event.getDamager() instanceof Player)) {
            return;
        }
        Player attacker = (Player) event.getDamager();
        Arena a1 = manager.getArenaByPlayer(attacker.getUniqueId());
        Arena a2 = manager.getArenaByPlayer(victim.getUniqueId());
        if (a1 == null && a2 == null) {
            return;
        }
        if (a1 != a2) {
            event.setCancelled(true);
            return;
        }
        Arena arena = a1;
        if (arena.getState() != GameState.IN_GAME) {
            event.setCancelled(true);
            return;
        }
        if (arena.isSpectator(victim) || arena.isSpectator(attacker)) {
            event.setCancelled(true);
            return;
        }
        if (arena.getType() == GameType.TNT_TAG) {
            if (arena.getGame() instanceof TntTagGame) {
                event.setCancelled(true);
                ((TntTagGame) arena.getGame()).tryTag(arena, attacker, victim);
            }
        } else {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player player = (Player) event.getEntity();
        Arena arena = manager.getArenaByPlayer(player.getUniqueId());
        if (arena == null) {
            return;
        }
        if (arena.getState() == GameState.IN_GAME) {
            event.getDrops().clear();
            event.setKeepInventory(true);
            arena.eliminate(player, player.getKiller());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Arena arena = manager.getArenaByPlayer(player.getUniqueId());
        if (arena != null) {
            Location lobby = arena.getLobby();
            if (lobby != null) {
                event.setRespawnLocation(lobby);
            }
            if (arena.getState() == GameState.IN_GAME && arena.isSpectator(player)) {
                player.setGameMode(GameMode.SPECTATOR);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        Arena arena = manager.getArenaByPlayer(player.getUniqueId());
        if (arena != null) {
            manager.leave(player);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDropItem(EntityDropItemEvent event) {
        if (event.getEntity() instanceof Player && manager.getArenaByPlayer(((Player) event.getEntity()).getUniqueId()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (manager.getArenaByPlayer(event.getPlayer().getUniqueId()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (manager.getArenaByPlayer(event.getPlayer().getUniqueId()) != null) {
            event.setCancelled(true);
        }
    }
}
