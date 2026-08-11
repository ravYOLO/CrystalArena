package com.crystalox.arena.scoreboard;

import com.crystalox.arena.ArenaPlugin;
import com.crystalox.arena.game.Arena;
import com.crystalox.arena.game.ArenaManager;
import com.crystalox.arena.game.GameState;
import com.crystalox.arena.util.Message;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

public class ArenaScoreboard {

    private final JavaPlugin plugin;
    private boolean running;

    public ArenaScoreboard(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (running) {
            return;
        }
        running = true;
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::refreshAll, 20L, 10L);
    }

    public void refreshAll() {
        ArenaManager manager = ArenaPlugin.getInstance().getArenaManager();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Arena arena = manager.getArenaByPlayer(player.getUniqueId());
            if (arena == null) {
                clearScoreboard(player);
            } else {
                applyScoreboard(player, arena, manager);
            }
        }
    }

    private void clearScoreboard(Player player) {
        Scoreboard sb = player.getScoreboard();
        if (sb == Bukkit.getScoreboardManager().getMainScoreboard()) {
            return;
        }
        Objective obj = sb.getObjective("crystalarena");
        if (obj != null) {
            resetOwnEntries(sb, obj);
            sb.clearSlot(DisplaySlot.SIDEBAR);
        }
    }

    private void applyScoreboard(Player player, Arena arena, ArenaManager manager) {
        Scoreboard sb = player.getScoreboard();
        Objective obj = sb.getObjective("crystalarena");
        if (obj == null || sb == Bukkit.getScoreboardManager().getMainScoreboard()) {
            sb = Bukkit.getScoreboardManager().getNewScoreboard();
            obj = sb.registerNewObjective("crystalarena", "dummy", Message.color("&6&lCrystalArena"));
        }
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        obj.setDisplayName(Message.color("&6&lCrystalArena"));
        resetOwnEntries(sb, obj);
        populate(obj, arena, manager);
        player.setScoreboard(sb);
    }

    private void resetOwnEntries(Scoreboard sb, Objective obj) {
        for (String entry : sb.getEntries()) {
            if (obj.getScore(entry).isScoreSet()) {
                sb.resetScores(entry);
            }
        }
    }

    private void populate(Objective obj, Arena arena, ArenaManager manager) {
        int score = 8;
        setScore(obj, "&7Arena: &f" + arena.getId(), score--);
        setScore(obj, "&7State: &f" + arena.getState().name(), score--);
        setScore(obj, "&7Players: &f" + arena.activeCount() + "&7/&f" + arena.getMaxPlayers(), score--);
        if (arena.getState() == GameState.STARTING) {
            setScore(obj, "&7Starts in: &f" + manager.getCountdown(arena), score--);
        } else if (arena.getState() == GameState.IN_GAME) {
            setScore(obj, "&7Left: &f" + arena.activeCount(), score--);
        }
    }

    private void setScore(Objective obj, String text, int s) {
        obj.getScore(Message.color(text)).setScore(s);
    }
}
