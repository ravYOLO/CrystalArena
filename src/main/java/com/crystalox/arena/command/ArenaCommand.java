package com.crystalox.arena.command;

import com.crystalox.arena.ArenaPlugin;
import com.crystalox.arena.game.Arena;
import com.crystalox.arena.game.ArenaManager;
import com.crystalox.arena.game.GameType;
import com.crystalox.arena.gui.ArenaGui;
import com.crystalox.arena.util.Message;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ArenaCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = Arrays.asList(
            "join", "leave", "list", "create", "delete", "setlobby", "setspawn",
            "setpos1", "setpos2", "setfloory", "forcestart", "stop", "reload");

    private static final List<String> ARENA_SUBCOMMANDS = Arrays.asList(
            "join", "delete", "setlobby", "setspawn", "setpos1", "setpos2",
            "setfloory", "forcestart", "stop");

    private static final List<String> GAME_TYPES = Arrays.asList("spleef", "tnttag");

    private final JavaPlugin plugin;
    private final ArenaManager manager;

    public ArenaCommand(JavaPlugin plugin) {
        this.plugin = plugin;
        this.manager = ArenaPlugin.getInstance().getArenaManager();
    }

    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player) {
                ArenaGui.open((Player) sender, manager);
            } else {
                sender.sendMessage(msg("usage"));
            }
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "join": join(sender, args); break;
            case "leave": leave(sender); break;
            case "list": list(sender); break;
            case "create": create(sender, args); break;
            case "delete": delete(sender, args); break;
            case "setlobby": setLobby(sender, args); break;
            case "setspawn": setSpawn(sender, args); break;
            case "setpos1": setPos1(sender, args); break;
            case "setpos2": setPos2(sender, args); break;
            case "setfloory": setFloorY(sender, args); break;
            case "forcestart": forceStart(sender, args); break;
            case "stop": stop(sender, args); break;
            case "reload": reload(sender); break;
            default: sender.sendMessage(msg("usage"));
        }
        return true;
    }

    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            return SUBCOMMANDS;
        }
        if (args.length == 2 && ARENA_SUBCOMMANDS.contains(args[0].toLowerCase())) {
            return arenaIds();
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("create")) {
            return GAME_TYPES;
        }
        return Collections.emptyList();
    }

    private List<String> arenaIds() {
        List<String> ids = new ArrayList<String>();
        for (Arena arena : manager.getAll()) {
            ids.add(arena.getId());
        }
        return ids;
    }

    private void join(CommandSender sender, String[] args) {
        Player player = player(sender);
        if (player == null || !requireUse(sender)) {
            return;
        }
        String id = args.length > 1 ? args[1] : "";
        Arena arena = manager.getArena(id);
        if (arena == null) {
            sender.sendMessage(msg("arena-not-found").replace("%arena%", id));
            return;
        }
        manager.join(player, arena);
    }

    private void leave(CommandSender sender) {
        Player player = player(sender);
        if (player == null || !requireUse(sender)) {
            return;
        }
        manager.leave(player);
    }

    private void list(CommandSender sender) {
        if (!requireUse(sender)) {
            return;
        }
        sender.sendMessage(msg("list-header"));
        for (Arena arena : manager.getAll()) {
            sender.sendMessage(msg("list-entry")
                    .replace("%arena%", arena.getId())
                    .replace("%state%", arena.getState().name())
                    .replace("%players%", String.valueOf(arena.activeCount()))
                    .replace("%max%", String.valueOf(arena.getMaxPlayers())));
        }
    }

    private void create(CommandSender sender, String[] args) {
        if (!requireAdmin(sender)) {
            return;
        }
        if (args.length < 3) {
            sender.sendMessage(msg("usage"));
            return;
        }
        GameType type;
        try {
            type = GameType.valueOf(args[2].toUpperCase());
        } catch (IllegalArgumentException ex) {
            sender.sendMessage(msg("usage"));
            return;
        }
        manager.createArena(args[1], type);
        sender.sendMessage(msg("created").replace("%arena%", args[1]));
    }

    private void delete(CommandSender sender, String[] args) {
        if (!requireAdmin(sender)) {
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(msg("usage"));
            return;
        }
        manager.deleteArena(args[1]);
        sender.sendMessage(msg("deleted").replace("%arena%", args[1]));
    }

    private void setLobby(CommandSender sender, String[] args) {
        Player player = adminPlayer(sender, args);
        if (player == null) {
            return;
        }
        Arena arena = requireArena(sender, args);
        if (arena == null) {
            return;
        }
        plugin.getConfig().set("arenas." + arena.getId() + ".lobby", mapFromLocation(player.getLocation()));
        plugin.saveConfig();
        manager.reload();
        sender.sendMessage(msg("lobby-set"));
    }

    private void setSpawn(CommandSender sender, String[] args) {
        Player player = adminPlayer(sender, args);
        if (player == null) {
            return;
        }
        Arena arena = requireArena(sender, args);
        if (arena == null) {
            return;
        }
        String path = "arenas." + arena.getId() + ".spawns";
        List<Map<?, ?>> spawns = plugin.getConfig().getMapList(path);
        spawns.add(mapFromLocation(player.getLocation()));
        plugin.getConfig().set(path, spawns);
        plugin.saveConfig();
        manager.reload();
        sender.sendMessage(msg("spawn-set").replace("%index%", String.valueOf(spawns.size())));
    }

    private void setPos1(CommandSender sender, String[] args) {
        setBound(sender, args, ".bounds.min", "pos1-set");
    }

    private void setPos2(CommandSender sender, String[] args) {
        setBound(sender, args, ".bounds.max", "pos2-set");
    }

    private void setBound(CommandSender sender, String[] args, String path, String messageKey) {
        Player player = adminPlayer(sender, args);
        if (player == null) {
            return;
        }
        Arena arena = requireArena(sender, args);
        if (arena == null) {
            return;
        }
        plugin.getConfig().set("arenas." + arena.getId() + path, mapFromLocation(player.getLocation()));
        plugin.saveConfig();
        manager.reload();
        sender.sendMessage(msg(messageKey));
    }

    private void setFloorY(CommandSender sender, String[] args) {
        Player player = adminPlayer(sender, args);
        if (player == null) {
            return;
        }
        Arena arena = requireArena(sender, args);
        if (arena == null) {
            return;
        }
        int y = player.getLocation().getBlockY();
        plugin.getConfig().set("arenas." + arena.getId() + ".game.floor-y", y);
        plugin.saveConfig();
        manager.reload();
        sender.sendMessage(msg("floor-y-set").replace("%y%", String.valueOf(y)));
    }

    private void forceStart(CommandSender sender, String[] args) {
        if (!requireAdmin(sender)) {
            return;
        }
        Arena arena = requireArena(sender, args);
        if (arena == null) {
            return;
        }
        manager.forcestart(arena);
        sender.sendMessage(msg("forcestart"));
    }

    private void stop(CommandSender sender, String[] args) {
        if (!requireAdmin(sender)) {
            return;
        }
        Arena arena = requireArena(sender, args);
        if (arena == null) {
            return;
        }
        manager.stop(arena);
        sender.sendMessage(msg("stop"));
    }

    private void reload(CommandSender sender) {
        if (!requireAdmin(sender)) {
            return;
        }
        plugin.reloadConfig();
        manager.reload();
        sender.sendMessage(msg("reloaded"));
    }

    private Player adminPlayer(CommandSender sender, String[] args) {
        if (!requireAdmin(sender)) {
            return null;
        }
        return player(sender);
    }

    private Arena requireArena(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(msg("usage"));
            return null;
        }
        Arena arena = manager.getArena(args[1]);
        if (arena == null) {
            sender.sendMessage(msg("arena-not-found").replace("%arena%", args[1]));
        }
        return arena;
    }

    private boolean requireAdmin(CommandSender sender) {
        return requirePerm(sender, "crystalox.arena.admin");
    }

    private boolean requireUse(CommandSender sender) {
        return requirePerm(sender, "crystalox.arena.use");
    }

    private boolean requirePerm(CommandSender sender, String perm) {
        if (sender.hasPermission(perm)) {
            return true;
        }
        sender.sendMessage(msg("no-permission"));
        return false;
    }

    private Player player(CommandSender sender) {
        if (sender instanceof Player) {
            return (Player) sender;
        }
        sender.sendMessage(msg("usage"));
        return null;
    }

    private Map<String, Object> mapFromLocation(Location location) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("x", location.getX());
        map.put("y", location.getY());
        map.put("z", location.getZ());
        map.put("yaw", (double) location.getYaw());
        map.put("pitch", (double) location.getPitch());
        return map;
    }

    private String msg(String key) {
        return Message.of(msgs(), key);
    }

    private ConfigurationSection msgs() {
        return plugin.getConfig().getConfigurationSection("settings.messages");
    }
}
