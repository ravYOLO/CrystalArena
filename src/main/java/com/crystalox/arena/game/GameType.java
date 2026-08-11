package com.crystalox.arena.game;

import com.crystalox.arena.games.spleef.SpleefGame;
import com.crystalox.arena.games.tnttag.TntTagGame;

public enum GameType {
    SPLEEF,
    TNT_TAG;

    public Game createGame() {
        switch (this) {
            case SPLEEF:
                return new SpleefGame();
            case TNT_TAG:
                return new TntTagGame();
            default:
                return null;
        }
    }
}
