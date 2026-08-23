package com.crystalox.arena.games.tnttag;

import com.crystalox.arena.game.Arena;
import com.crystalox.arena.game.Game;
import com.crystalox.arena.game.GameState;
import com.crystalox.arena.util.Message;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

public class TntTagGame implements Game {

    private UUID tagger;
    private int tagSeconds;
    private int timer;
    private JavaPlugin plugin;

    @Override
    public String getName() {
        return "tnttag";
    }

    @Override
    public void onStart(Arena arena) {
        plugin = arena.getPlugin();
        ConfigurationSection g = arena.getGameSection();
        tagSeconds = g.getInt("tag-seconds", 15);
        timer = tagSeconds;
        List<UUID> actives = new ArrayList<>();
        for (UUID u : arena.getPlayers()) {
            Player p = Bukkit.getPlayer(u);
            if (p != null && p.isOnline() && !arena.isSpectator(p)) {
                actives.add(u);
            }
        }
        if (actives.isEmpty()) {
            arena.getManager().endGame(arena, null);
            return;
        }
        applyTag(arena, actives.get(new Random().nextInt(actives.size())));
        for (UUID u : arena.getPlayers()) {
            Player p = Bukkit.getPlayer(u);
            if (p != null && p.isOnline() && !arena.isSpectator(p)) {
                p.teleport(arena.randomSpawn());
            }
        }
    }

    private void applyTag(Arena arena, UUID uuid) {
        tagger = uuid;
        timer = tagSeconds;
        Player p = Bukkit.getPlayer(uuid);
        if (p == null) return;
        ItemStack tnt = new ItemStack(Material.TNT, 1);
        p.getInventory().setHelmet(tnt);
        p.sendMessage(Message.of(msgs(arena), "you-are-tag"));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 2f);
    }

    @Override
    public void onTick(Arena arena) {
        if (tagger == null) {
            repick(arena);
            return;
        }
        Player tagPlayer = Bukkit.getPlayer(tagger);
        if (tagPlayer == null || !arena.isPlayer(tagPlayer)) {
            repick(arena);
            return;
        }
        if (arena.isSpectator(tagPlayer)) {
            repick(arena);
            return;
        }
        timer--;
        if (timer <= 0) {
            arena.getWorld().strikeLightningEffect(tagPlayer.getLocation());
            arena.eliminate(tagPlayer, null);
            arena.broadcast(Message.of(msgs(arena), "eliminated-tag").replace("%player%", tagPlayer.getName()));
            if (arena.getState() == GameState.IN_GAME) {
                repick(arena);
            } else {
                tagger = null;
                return;
            }
            return;
        }
        tagPlayer.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(Message.of(msgs(arena), "tag-timer").replace("%time%", String.valueOf(timer))));
    }

    public boolean tryTag(Arena arena, Player attacker, Player victim) {
        if (!attacker.getUniqueId().equals(tagger)) return false;
        if (arena.isSpectator(victim)) return false;
        removeTntHelmet(attacker);
        arena.broadcast(Message.of(msgs(arena), "tag-changed").replace("%player%", victim.getName()));
        applyTag(arena, victim.getUniqueId());
        return true;
    }

    private void repick(Arena arena) {
        if (tagger != null) {
            removeTntHelmet(Bukkit.getPlayer(tagger));
        }
        List<UUID> actives = new ArrayList<>();
        for (UUID u : arena.getPlayers()) {
            Player p = Bukkit.getPlayer(u);
            if (p != null && p.isOnline() && !arena.getSpectators().contains(u)) {
                actives.add(u);
            }
        }
        if (actives.isEmpty()) return;
        if (actives.size() == 1) {
            arena.getManager().endGame(arena, actives.get(0));
            return;
        }
        UUID newTag = actives.get(new Random().nextInt(actives.size()));
        if (newTag.equals(tagger)) newTag = actives.get(0);
        applyTag(arena, newTag);
    }

    private void removeTntHelmet(Player p) {
        if (p == null) return;
        if (p.getInventory().getHelmet() != null && p.getInventory().getHelmet().getType() == Material.TNT) {
            p.getInventory().setHelmet(null);
        }
    }

    @Override
    public void onEliminate(Arena arena, Player player, Player killer) {
        removeTntHelmet(player);
        if (player.getUniqueId().equals(tagger)) {
            tagger = null;
        }
    }

    @Override
    public void onPlayerJoin(Arena arena, Player player) {
    }

    @Override
    public void onPlayerLeave(Arena arena, Player player) {
    }

    @Override
    public void onBlockBreak(Arena arena, Player player, Block block) {
    }

    @Override
    public void onEnd(Arena arena) {
    }

    @Override
    public void onReset(Arena arena) {
        for (UUID u : new ArrayList<>(arena.getPlayers())) {
            removeTntHelmet(Bukkit.getPlayer(u));
        }
        tagger = null;
        timer = 0;
    }

    private static ConfigurationSection msgs(Arena arena) {
        return arena.getPlugin().getConfig().getConfigurationSection("settings.messages");
    }
}
