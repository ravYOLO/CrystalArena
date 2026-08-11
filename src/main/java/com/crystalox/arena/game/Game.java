package com.crystalox.arena.game;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;

public interface Game {

    String getName();

    void onStart(Arena arena);

    void onTick(Arena arena);

    void onPlayerJoin(Arena arena, Player player);

    void onPlayerLeave(Arena arena, Player player);

    void onEliminate(Arena arena, Player player, Player killer);

    default void onBlockBreak(Arena arena, Player player, Block block) {
    }

    void onEnd(Arena arena);

    void onReset(Arena arena);
}
