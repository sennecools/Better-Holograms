package com.betterholograms;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HoloCommandsTest {
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
    @TempDir
    private Path folder;
    private Path path;
    private Config config;
    private int published;

    private static CommandSourceStack console(int permissionLevel) {
        return new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, permissionLevel, "test",
                Component.literal("test"), null, null);
    }

    private static Holo holo(String id) {
        return new Holo(id, "minecraft:overworld", 1.5, 64, -3.25, 0, "center", 1, 0, 200, false, true,
                List.of("first", "second"));
    }

    private static List<String> ids(Config config) {
        return config.holograms().stream().map(Holo::id).toList();
    }

    @BeforeEach
    void register() throws IOException {
        path = folder.resolve("betterholograms.json");
        config = new Config("Test", List.of(holo("spawn"), holo("shop")));
        config.save(path);
        new HoloCommands(path, () -> config, (server, next) -> {
            config = next;
            published++;
        }).register(dispatcher);
    }

    @Test
    void registersTheWholeTreeForAdminsOnly() {
        CommandNode<CommandSourceStack> root = dispatcher.getRoot().getChild("holo");

        assertEquals(Set.of("list", "reload", "create", "move", "remove", "tp"),
                root.getChildren().stream().map(CommandNode::getName).collect(Collectors.toSet()));
        assertFalse(root.canUse(console(1)));
        assertTrue(root.canUse(console(2)));
    }

    @Test
    void positionCommandsAreForPlayersOnly() {
        for (String command : List.of("create new", "move spawn", "tp spawn")) {
            assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("holo " + command, console(4)));
        }
        assertEquals(0, published);
    }

    @Test
    void listReturnsTheCount() throws CommandSyntaxException {
        assertEquals(2, dispatcher.execute("holo list", console(2)));
        assertEquals("spawn: minecraft:overworld 1.50 64.00 -3.25, 2 lines", HoloCommands.describe(holo("spawn")));
    }

    @Test
    void removeSavesAndPublishes() throws Exception {
        dispatcher.execute("holo remove spawn", console(2));

        assertEquals(List.of("shop"), ids(config));
        assertEquals(List.of("shop"), ids(Config.load(path)));
        assertEquals(1, published);
    }

    @Test
    void editKeepsHandEditsThatWereNotReloaded() throws Exception {
        new Config("Renamed", List.of(holo("spawn"), holo("shop"), holo("rules"))).save(path);

        dispatcher.execute("holo remove spawn", console(2));

        assertEquals("Renamed", config.serverName());
        assertEquals(List.of("shop", "rules"), ids(config));
    }

    @Test
    void unknownIdChangesNothing() throws IOException {
        String before = Files.readString(path);

        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("holo remove nope", console(2)));

        assertEquals(before, Files.readString(path));
        assertEquals(0, published);
    }

    @Test
    void brokenFileIsReportedAndNeverOverwritten() throws IOException {
        Config before = config;
        Files.writeString(path, "{ broken");

        for (String command : List.of("reload", "remove spawn")) {
            assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("holo " + command, console(2)));
        }

        assertSame(before, config);
        assertEquals("{ broken", Files.readString(path));
        assertEquals(0, published);
    }

    @Test
    void brokenFileAtStartupRecoversThroughReload() throws Exception {
        Files.writeString(path, "{ broken");

        config = BetterHolograms.loadOrEmpty(path);

        assertEquals(List.of(), config.holograms());
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("holo remove spawn", console(2)));
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("holo reload", console(2)));
        assertEquals("{ broken", Files.readString(path));
        assertEquals(0, published);

        new Config("Fixed", List.of(holo("rules"))).save(path);
        dispatcher.execute("holo reload", console(2));

        assertEquals("Fixed", config.serverName());
        assertEquals(List.of("rules"), ids(config));
        assertEquals(1, published);
    }

    @Test
    void unreadableFileAtStartupGivesNoHolograms() throws IOException {
        Path unreadable = Files.createDirectory(folder.resolve("directory.json"));

        assertEquals(List.of(), BetterHolograms.loadOrEmpty(unreadable).holograms());
        assertTrue(Files.isDirectory(unreadable));
    }

    @Test
    void reloadPublishesTheFile() throws Exception {
        new Config("Test", List.of(holo("rules"))).save(path);

        dispatcher.execute("holo reload", console(2));

        assertEquals(List.of("rules"), ids(config));
    }

    @Test
    void addRefusesADuplicate() throws CommandSyntaxException {
        List<Holo> holograms = new ArrayList<>(List.of(holo("spawn")));

        assertThrows(CommandSyntaxException.class, () -> HoloCommands.add(holograms, holo("spawn")));
        HoloCommands.add(holograms, holo("shop"));

        assertEquals(1, HoloCommands.indexOf(holograms, "shop"));
        assertEquals(2, holograms.size());
    }
}
