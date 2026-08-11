package com.crystalox.arena.util;

public final class Format {

    private Format() {
    }

    public static String time(int seconds) {
        int minutes = seconds / 60;
        int rest = seconds % 60;
        if (minutes > 0) {
            return minutes + "m " + rest + "s";
        }
        return rest + "s";
    }
}
