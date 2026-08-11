package com.crystalox.arena.reward;

import com.crystalox.arena.economy.EconomyBridge;
import com.crystalox.arena.game.Arena;
import com.crystalox.arena.util.Message;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.UUID;

public class RewardManager {

    private final JavaPlugin plugin;

    public RewardManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void endGame(Arena arena, UUID winnerUuid) {
        ConfigurationSection rw = plugin.getConfig().getConfigurationSection("settings.rewards");
        int winMoney = rw.getInt("win-money", 100);
        int loseMoney = rw.getInt("lose-money", 25);
        Player winner = winnerUuid == null ? null : Bukkit.getPlayer(winnerUuid);
        if (winner != null) {
            arena.broadcast(Message.of(msgs(), "game-win").replace("%player%", winner.getName()));
            grant(winner, winMoney, "you-won");
        } else {
            arena.broadcast(Message.of(msgs(), "game-cancelled"));
        }
        for (UUID u : new ArrayList<UUID>(arena.getPlayers())) {
            if (u.equals(winnerUuid)) {
                continue;
            }
            Player p = Bukkit.getPlayer(u);
            if (p != null && !arena.isSpectator(p)) {
                p.sendMessage(Message.of(msgs(), "game-lose").replace("%winner%", winner == null ? "?" : winner.getName()));
                grant(p, loseMoney, "you-lost");
            }
        }
    }

    private void grant(Player p, int money, String msgKey) {
        if (EconomyBridge.deposit(p, money)) {
            p.sendMessage(Message.of(msgs(), msgKey).replace("%money%", String.valueOf(money)));
        } else {
            p.sendMessage(Message.of(msgs(), "economy-missing"));
        }
    }

    private ConfigurationSection msgs() {
        return plugin.getConfig().getConfigurationSection("settings.messages");
    }
}

