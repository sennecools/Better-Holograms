package com.betterholograms;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaceholdersTest {
    private static final Map<String, Class<?>> INSTALLED = Map.of(
            "com.simpleeconomy.command.EconomyRuntime", EconomyRuntime.class,
            "com.simpleeconomy.api.AccountSnapshot", Account.class,
            "com.betterleveling.api.internal.ApiInstaller", ApiInstaller.class,
            "com.betterleveling.service.GameplayService", GameplayService.class,
            "com.betterleveling.service.ServiceState$PlayerEntry", PlayerEntry.class,
            "com.betterevents.BetterEvents", BetterEvents.class,
            "com.betterevents.Presentation", Presentation.class);

    @BeforeEach
    void reset() {
        EconomyRuntime.running = null;
        ApiInstaller.service = null;
        BetterEvents.controller = null;
    }

    @Test
    void absentModsStillFillEveryKey() {
        Map<String, String> values = values(Map.of());
        assertEquals(15, values.size());
        assertEquals("My server", values.get("server_name"));
        assertEquals("3", values.get("online"));
        assertEquals("20", values.get("max_players"));
        assertEquals("19.9", values.get("tps"));
        assertEquals("-", values.get("active_event"));
        for (int rank = 1; rank <= 5; rank++) {
            assertEquals("-", values.get("top_coins_" + rank));
            assertEquals("-", values.get("top_level_" + rank));
        }
    }

    @Test
    void installedButStoppedModsReadAsEmpty() {
        assertEquals(values(Map.of()), values(INSTALLED));
    }

    @Test
    void ranksCoinsInTheOrderOfTheEconomy() {
        EconomyRuntime.running = new EconomyRuntime(new Economy(new Cache(List.of(
                new Account(Optional.of("Ann"), 900), new Account(Optional.empty(), 50)))));
        Map<String, String> values = values(INSTALLED);
        assertEquals("Ann - $900", values.get("top_coins_1"));
        assertEquals("Unknown - $50", values.get("top_coins_2"));
        assertEquals("-", values.get("top_coins_3"));
    }

    @Test
    void ranksLevelsByLevelThenTotalXpThenName() {
        ApiInstaller.service = new GameplayService(new Progress("Low", 2, 999), new Progress("Zed", 7, 10),
                new Progress("Bob", 7, 10), new Progress("Top", 7, 50), new Progress("Mid", 5, 1),
                new Progress("Out", 1, 0));
        Map<String, String> values = values(INSTALLED);
        assertEquals(List.of("Top - Level 7", "Bob - Level 7", "Zed - Level 7", "Mid - Level 5", "Low - Level 2"),
                IntStream.rangeClosed(1, 5).mapToObj(rank -> values.get("top_level_" + rank)).toList());
    }

    @Test
    void showsTheRunningEventBeforeTheNextOne() {
        BetterEvents.controller = new Controller(new Round("trivia", 90_000), 600_000);
        assertEquals("Event trivia (2 min left)", values(INSTALLED).get("active_event"));
        BetterEvents.controller = new Controller(null, 600_000);
        assertEquals("Next event in 10 min", values(INSTALLED).get("active_event"));
        BetterEvents.controller = new Controller(null, -5);
        assertEquals("Next event soon", values(INSTALLED).get("active_event"));
    }

    @Test
    void anIncompatibleModLeavesTheOthersWorking() {
        Map<String, Class<?>> changed = new HashMap<>(INSTALLED);
        changed.put("com.simpleeconomy.command.EconomyRuntime", String.class);
        BetterEvents.controller = new Controller(null, 600_000);
        Map<String, String> values = values(changed);
        assertEquals("-", values.get("top_coins_1"));
        assertEquals("Next event in 10 min", values.get("active_event"));
    }

    @Test
    void aFailingReadIsEmptyAndRecovers() {
        OptionalMods mods = mods(INSTALLED);
        EconomyRuntime.running = new EconomyRuntime(new Economy(null));
        assertTrue(mods.topCoins(5).isEmpty());
        EconomyRuntime.running = new EconomyRuntime(new Economy(new Cache(List.of(new Account(Optional.of("Ann"), 1)))));
        assertEquals(List.of("Ann - $1"), mods.topCoins(5));
    }

    @Test
    void tpsIsCappedAtTheTickRate() {
        assertEquals(20, Placeholders.tps(0, 20));
        assertEquals(20, Placeholders.tps(10_000_000, 20));
        assertEquals(10, Placeholders.tps(100_000_000, 20));
    }

    private static Map<String, String> values(Map<String, Class<?>> installed) {
        return Placeholders.values("My server", 3, 20, 19.94, mods(installed));
    }

    private static OptionalMods mods(Map<String, Class<?>> installed) {
        return new OptionalMods(name -> {
            Class<?> found = installed.get(name);
            if (found == null) {
                throw new ClassNotFoundException(name);
            }
            return found;
        });
    }

    private record EconomyRuntime(Economy economy) {
        private static EconomyRuntime running;

        static Optional<EconomyRuntime> current() {
            return Optional.ofNullable(running);
        }
    }

    private record Economy(Cache cache) {
        String format(long amount) {
            return "$" + amount;
        }
    }

    private record Cache(List<Account> accounts) {
        List<Account> top(int limit) {
            return accounts.subList(0, Math.min(limit, accounts.size()));
        }
    }

    private record Account(Optional<String> lastKnownName, long balance) {
    }

    private static final class ApiInstaller {
        private static GameplayService service;

        static Object current() {
            return service;
        }
    }

    private static final class GameplayService {
        private final ServiceState state;

        private GameplayService(Progress... rows) {
            Map<String, PlayerEntry> players = new HashMap<>();
            for (Progress row : rows) {
                players.put(row.lastKnownName(), new PlayerEntry(row));
            }
            state = new ServiceState(players);
        }
    }

    private record ServiceState(Map<String, PlayerEntry> players) {
    }

    private record PlayerEntry(Progress record) {
    }

    private record Progress(String lastKnownName, int level, long totalXp) {
    }

    private static final class BetterEvents {
        private static Controller controller;

        static Controller controller() {
            return controller;
        }
    }

    private record Controller(Round current, long nextStart) {
        long now() {
            return 0;
        }
    }

    private record Round(String type, long endMillis) {
    }

    private static final class Presentation {
        static String displayName(String type) {
            return "Event " + type;
        }
    }
}
