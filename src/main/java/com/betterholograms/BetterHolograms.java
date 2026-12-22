package com.betterholograms;

import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Display;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

@Mod(BetterHolograms.MOD_ID)
public final class BetterHolograms {
    public static final String MOD_ID = "betterholograms";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int REFRESH_TICKS = 15 * 20;

    private final Path path = FMLPaths.CONFIGDIR.get().resolve(MOD_ID + ".json");
    private final Placeholders placeholders = new Placeholders();
    // Exists before any level loads, so that stale displays in spawn chunks are cleaned up too.
    private final Displays displays = new Displays();
    private Config config;
    private boolean running;
    private boolean refreshing;
    private int spawned;
    private int ticks;

    public BetterHolograms() {
        IEventBus events = NeoForge.EVENT_BUS;
        events.addListener(this::registerCommands);
        events.addListener(this::serverStarting);
        events.addListener(this::serverStarted);
        events.addListener(this::serverTick);
        events.addListener(this::serverStopping);
        events.addListener(this::entityJoined);
    }

    private void registerCommands(RegisterCommandsEvent event) {
        new HoloCommands(path, () -> config, this::publish).register(event.getDispatcher());
    }

    private void serverStarting(ServerStartingEvent event) {
        config = loadOrEmpty(path);
    }

    // A bad hologram file must not keep the server down; it stays untouched until an admin fixes it.
    static Config loadOrEmpty(Path path) {
        try {
            Config loaded = Config.load(path);
            logLoaded(loaded, path);
            return loaded;
        } catch (IOException e) {
            LOGGER.error("Could not load {}, starting without holograms. Fix the file and run /holo reload.", path, e);
            return new Config(Config.DEFAULT_SERVER_NAME, List.of());
        }
    }

    private static void logLoaded(Config config, Path path) {
        LOGGER.info("Loaded {} holograms from {}", config.holograms().size(), path);
    }

    private void serverStarted(ServerStartedEvent event) {
        running = true;
        refresh(event.getServer());
    }

    private void serverTick(ServerTickEvent.Post event) {
        if (running && ++ticks >= REFRESH_TICKS) {
            refresh(event.getServer());
        }
    }

    private void serverStopping(ServerStoppingEvent event) {
        running = false;
        displays.clear(event.getServer());
    }

    private void entityJoined(EntityJoinLevelEvent event) {
        displays.joined(event);
        if (refreshing && !event.isCanceled() && event.getEntity() instanceof Display.TextDisplay) {
            spawned++;
        }
    }

    private void publish(MinecraftServer server, Config next) {
        config = next;
        logLoaded(next, path);
        refresh(server);
    }

    private void refresh(MinecraftServer server) {
        ticks = 0;
        spawned = 0;
        refreshing = true;
        try {
            displays.refresh(server, config, placeholders.snapshot(server, config.serverName()));
        } finally {
            refreshing = false;
        }
        if (spawned > 0) {
            LOGGER.info("Spawned {} hologram displays", spawned);
        }
    }
}
