package com.betterholograms;

import net.minecraft.server.MinecraftServer;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Values for the hologram placeholders, read from memory only. Server thread only. */
public final class Placeholders {
    static final int TOP_SIZE = 5;
    static final String NONE = "-";

    private OptionalMods mods;

    public Map<String, String> snapshot(MinecraftServer server, String serverName) {
        if (mods == null) {
            ClassLoader loader = Placeholders.class.getClassLoader();
            mods = new OptionalMods(name -> Class.forName(name, false, loader));
        }
        double tps = tps(server.getAverageTickTimeNanos(), server.tickRateManager().tickrate());
        return values(serverName, server.getPlayerCount(), server.getMaxPlayers(), tps, mods);
    }

    static Map<String, String> values(String serverName, int online, int maxPlayers, double tps, OptionalMods mods) {
        Map<String, String> values = new HashMap<>();
        values.put("server_name", serverName);
        values.put("online", Integer.toString(online));
        values.put("max_players", Integer.toString(maxPlayers));
        values.put("tps", String.format(Locale.ROOT, "%.1f", tps));
        ranked(values, "top_coins_", mods.topCoins(TOP_SIZE));
        ranked(values, "top_level_", mods.topLevels(TOP_SIZE));
        values.put("active_event", mods.event().orElse(NONE));
        return Map.copyOf(values);
    }

    static double tps(long averageTickNanos, float tickRate) {
        return Math.min(tickRate, (double) TimeUnit.SECONDS.toNanos(1) / Math.max(1, averageTickNanos));
    }

    private static void ranked(Map<String, String> values, String prefix, List<String> entries) {
        for (int rank = 1; rank <= TOP_SIZE; rank++) {
            values.put(prefix + rank, rank <= entries.size() ? entries.get(rank - 1) : NONE);
        }
    }
}
