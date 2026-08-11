package com.crystalox.arena.gui;

import com.crystalox.arena.ArenaPlugin;
import com.crystalox.arena.game.Arena;
import com.crystalox.arena.game.ArenaManager;
import com.crystalox.arena.game.GameState;
import com.crystalox.arena.util.Message;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ArenaGui {

    public ArenaGui(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(new GuiListener(plugin), plugin);
    }

    public static void open(Player player, ArenaManager manager) {
        ArrayList<Arena> arenas = new ArrayList<Arena>(manager.getAll());
        if (arenas.isEmpty()) {
            return;
        }
        int rows = Math.min(6, Math.max(1, (arenas.size() + 8) / 9));
        Inventory inv = Bukkit.createInventory(null, rows * 9, Message.color("&8Arena Selector"));
        int index = 0;
        for (Arena arena : arenas) {
            inv.setItem(index++, iconFor(arena));
        }
        player.openInventory(inv);
    }

    private static ItemStack iconFor(Arena arena) {
        ItemStack icon = new ItemStack(materialFor(arena.getState()));
        ItemMeta meta = icon.getItemMeta();
        meta.setDisplayName(Message.color(colorFor(arena.getState()) + arena.getId()));
        meta.setLore(loreFor(arena));
        icon.setItemMeta(meta);
        return icon;
    }

    private static Material materialFor(GameState state) {
        switch (state) {
            case STARTING:
                return Material.GOLD_INGOT;
            case IN_GAME:
                return Material.RED_STAINED_GLASS_PANE;
            case ENDING:
                return Material.GRAY_STAINED_GLASS_PANE;
            default:
                return Material.EMERALD;
        }
    }

    private static String colorFor(GameState state) {
        switch (state) {
            case STARTING:
                return "&6";
            case IN_GAME:
                return "&c";
            case ENDING:
                return "&7";
            default:
                return "&a";
        }
    }

    private static List<String> loreFor(Arena arena) {
        return Arrays.asList(
                Message.color("&7Type: &e" + arena.getType().name()),
                Message.color("&7Players: &e" + arena.activeCount() + "&7/&e" + arena.getMaxPlayers()),
                Message.color("&7Click to join"));
    }

    private static class GuiListener implements Listener {

        private final ArenaManager manager;

        GuiListener(JavaPlugin plugin) {
            manager = ArenaPlugin.getInstance().getArenaManager();
        }

        @EventHandler
        public void onClick(InventoryClickEvent event) {
            if (!event.getView().getTitle().equals(Message.color("&8Arena Selector"))) {
                return;
            }
            event.setCancelled(true);
            ItemStack item = event.getCurrentItem();
            if (item == null || event.getClickedInventory() != event.getView().getTopInventory()
                    || !item.hasItemMeta() || !item.getItemMeta().hasDisplayName()) {
                return;
            }
            Player player = (Player) event.getWhoClicked();
            Arena arena = manager.getArena(ChatColor.stripColor(item.getItemMeta().getDisplayName()));
            if (arena == null) {
                return;
            }
            player.closeInventory();
            manager.join(player, arena);
        }

        @EventHandler
        public void onClose(InventoryCloseEvent event) {
        }
    }
}
