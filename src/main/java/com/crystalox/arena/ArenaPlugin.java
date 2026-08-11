package com.crystalox.arena;

import com.crystalox.arena.command.ArenaCommand;
import com.crystalox.arena.game.ArenaManager;
import com.crystalox.arena.gui.ArenaGui;
import com.crystalox.arena.listener.GameListener;
import com.crystalox.arena.reward.RewardManager;
import com.crystalox.arena.stats.StatsManager;
import org.bukkit.plugin.java.JavaPlugin;

public class ArenaPlugin extends JavaPlugin {

    private static ArenaPlugin instance;
    private ArenaManager arenaManager;
    private StatsManager statsManager;
    private RewardManager rewardManager;

    public static ArenaPlugin getInstance() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        arenaManager = new ArenaManager(this);
        statsManager = new StatsManager(this);
        rewardManager = new RewardManager(this);
        getServer().getPluginManager().registerEvents(new GameListener(this), this);
        new ArenaGui(this);
        getCommand("arena").setExecutor(new ArenaCommand(this));
        getCommand("arena").setTabCompleter(new ArenaCommand(this));
        getLogger().info("CrystalArena v" + getDescription().getVersion() + " enabled");
    }

    @Override
    public void onDisable() {
        if (arenaManager != null) {
            arenaManager.saveAll();
        }
        if (statsManager != null) {
            statsManager.saveAll();
        }
        instance = null;
    }

    public ArenaManager getArenaManager() {
        return arenaManager;
    }

    public StatsManager getStatsManager() {
        return statsManager;
    }

    public RewardManager getRewardManager() {
        return rewardManager;
    }
}
