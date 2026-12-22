package com.betterholograms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/** Reads the in-memory state of SimpleEconomy, Better-Leveling and Better-Events when they are installed. */
final class OptionalMods {
    private static final Logger LOGGER = LoggerFactory.getLogger("betterholograms");
    private static final String UNKNOWN_PLAYER = "Unknown";

    @FunctionalInterface
    interface Classes {
        Class<?> find(String name) throws ClassNotFoundException;
    }

    @FunctionalInterface
    private interface Ranking {
        List<String> top(int limit) throws ReflectiveOperationException;
    }

    @FunctionalInterface
    private interface Status {
        Optional<String> read() throws ReflectiveOperationException;
    }

    @FunctionalInterface
    private interface Binder<T> {
        T bind(Classes classes) throws ReflectiveOperationException;
    }

    @FunctionalInterface
    private interface Read<T, R> {
        R from(T reader) throws ReflectiveOperationException;
    }

    private record Leveled(String name, int level, long totalXp) {
        private static final Comparator<Leveled> RANKING = Comparator.comparingInt(Leveled::level)
                .thenComparingLong(Leveled::totalXp).reversed()
                .thenComparing(Leveled::name);
    }

    private static final class Source<T> {
        private final String mod;
        private final T reader;
        private boolean warned;

        private Source(String mod, Classes classes, Binder<T> binder) {
            this.mod = mod;
            this.reader = bind(mod, classes, binder);
        }

        private static <T> T bind(String mod, Classes classes, Binder<T> binder) {
            try {
                return binder.bind(classes);
            } catch (ClassNotFoundException e) {
                LOGGER.info("{} placeholders are off: {} not found", mod, e.getMessage());
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                LOGGER.warn("{} is installed but incompatible, its placeholders stay empty", mod, e);
            }
            return null;
        }

        private <R> R read(Read<T, R> read, R absent) {
            if (reader == null) {
                return absent;
            }
            try {
                return read.from(reader);
            } catch (ReflectiveOperationException | RuntimeException e) {
                if (!warned) {
                    warned = true;
                    LOGGER.warn("Could not read {}, its placeholders stay empty while this lasts", mod, e);
                }
                return absent;
            }
        }
    }

    private final Source<Ranking> economy;
    private final Source<Ranking> leveling;
    private final Source<Status> events;

    OptionalMods(Classes classes) {
        economy = new Source<>("SimpleEconomy", classes, OptionalMods::economy);
        leveling = new Source<>("Better-Leveling", classes, OptionalMods::leveling);
        events = new Source<>("Better-Events", classes, OptionalMods::events);
    }

    /** The richest players, best first. */
    List<String> topCoins(int limit) {
        return economy.read(ranking -> ranking.top(limit), List.of());
    }

    /** The players with the highest level, best first. */
    List<String> topLevels(int limit) {
        return leveling.read(ranking -> ranking.top(limit), List.of());
    }

    /** The running event or else the next one; empty when Better-Events is not running. */
    Optional<String> event() {
        return events.read(Status::read, Optional.empty());
    }

    private static Ranking economy(Classes classes) throws ReflectiveOperationException {
        Class<?> runtime = classes.find("com.simpleeconomy.command.EconomyRuntime");
        Class<?> account = classes.find("com.simpleeconomy.api.AccountSnapshot");
        Method current = method(runtime, "current");
        Method service = method(runtime, "economy");
        Method cache = method(service.getReturnType(), "cache");
        Method format = method(service.getReturnType(), "format", long.class);
        Method top = method(cache.getReturnType(), "top", int.class);
        Method name = method(account, "lastKnownName");
        Method balance = method(account, "balance");
        return limit -> {
            Optional<?> running = (Optional<?>) current.invoke(null);
            if (running.isEmpty()) {
                return List.of();
            }
            Object economy = service.invoke(running.get());
            List<String> lines = new ArrayList<>();
            for (Object entry : (List<?>) top.invoke(cache.invoke(economy), limit)) {
                Optional<?> known = (Optional<?>) name.invoke(entry);
                String player = known.isPresent() ? (String) known.get() : UNKNOWN_PLAYER;
                lines.add(player + " - " + format.invoke(economy, balance.invoke(entry)));
            }
            return lines;
        };
    }

    // Better-Leveling has no ranking API, so this reads the immutable cache its service already keeps.
    private static Ranking leveling(Classes classes) throws ReflectiveOperationException {
        Method current = method(classes.find("com.betterleveling.api.internal.ApiInstaller"), "current");
        Field state = classes.find("com.betterleveling.service.GameplayService").getDeclaredField("state");
        state.setAccessible(true);
        Method players = method(state.getType(), "players");
        Method progress = method(classes.find("com.betterleveling.service.ServiceState$PlayerEntry"), "record");
        Method name = method(progress.getReturnType(), "lastKnownName");
        Method level = method(progress.getReturnType(), "level");
        Method totalXp = method(progress.getReturnType(), "totalXp");
        return limit -> {
            Object service = current.invoke(null);
            if (service == null) {
                return List.of();
            }
            List<Leveled> ranked = new ArrayList<>();
            for (Object entry : ((Map<?, ?>) players.invoke(state.get(service))).values()) {
                Object row = progress.invoke(entry);
                ranked.add(new Leveled((String) name.invoke(row), (int) level.invoke(row), (long) totalXp.invoke(row)));
            }
            return ranked.stream().sorted(Leveled.RANKING).limit(limit)
                    .map(player -> player.name() + " - Level " + player.level()).toList();
        };
    }

    private static Status events(Classes classes) throws ReflectiveOperationException {
        Method controller = method(classes.find("com.betterevents.BetterEvents"), "controller");
        Method current = method(controller.getReturnType(), "current");
        Method now = method(controller.getReturnType(), "now");
        Method nextStart = method(controller.getReturnType(), "nextStart");
        Method type = method(current.getReturnType(), "type");
        Method end = method(current.getReturnType(), "endMillis");
        Method title = method(classes.find("com.betterevents.Presentation"), "displayName", type.getReturnType());
        return () -> {
            Object running = controller.invoke(null);
            if (running == null) {
                return Optional.empty();
            }
            long time = (long) now.invoke(running);
            Object round = current.invoke(running);
            if (round != null) {
                long left = minutes((long) end.invoke(round) - time);
                return Optional.of(title.invoke(null, type.invoke(round)) + " (" + left + " min left)");
            }
            long wait = minutes((long) nextStart.invoke(running) - time);
            return Optional.of(wait > 1 ? "Next event in " + wait + " min" : "Next event soon");
        };
    }

    private static long minutes(long millis) {
        return Math.max(1, Math.ceilDiv(millis, TimeUnit.MINUTES.toMillis(1)));
    }

    private static Method method(Class<?> owner, String name, Class<?>... parameters) throws NoSuchMethodException {
        Method method = owner.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }
}
