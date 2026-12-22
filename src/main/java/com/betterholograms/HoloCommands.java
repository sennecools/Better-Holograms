package com.betterholograms;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

final class HoloCommands {
    private static final int ADMIN_LEVEL = 2;
    private static final String ID = "id";
    private static final DynamicCommandExceptionType UNKNOWN =
            new DynamicCommandExceptionType(id -> Component.literal("There is no hologram called " + id));
    private static final DynamicCommandExceptionType EXISTS =
            new DynamicCommandExceptionType(id -> Component.literal("There is already a hologram called " + id));
    private static final DynamicCommandExceptionType INVALID =
            new DynamicCommandExceptionType(reason -> Component.literal("Invalid hologram: " + reason));
    private static final DynamicCommandExceptionType NO_LEVEL =
            new DynamicCommandExceptionType(name -> Component.literal("Dimension " + name + " is not loaded"));
    private static final DynamicCommandExceptionType CONFIG =
            new DynamicCommandExceptionType(reason -> Component.literal("Nothing changed, config error: " + reason));

    private final Path path;
    private final Supplier<Config> current;
    private final BiConsumer<MinecraftServer, Config> publish;

    HoloCommands(Path path, Supplier<Config> current, BiConsumer<MinecraftServer, Config> publish) {
        this.path = path;
        this.current = current;
        this.publish = publish;
    }

    @FunctionalInterface
    interface Edit {
        void apply(List<Holo> holograms) throws CommandSyntaxException;
    }

    void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("holo")
                .requires(source -> source.hasPermission(ADMIN_LEVEL))
                .then(Commands.literal("list").executes(this::list))
                .then(Commands.literal("reload").executes(this::reload))
                .then(Commands.literal("create")
                        .then(Commands.argument(ID, StringArgumentType.word()).executes(this::create)))
                .then(Commands.literal("move").then(existing().executes(this::move)))
                .then(Commands.literal("remove").then(existing().executes(this::remove)))
                .then(Commands.literal("tp").then(existing().executes(this::teleport))));
    }

    private RequiredArgumentBuilder<CommandSourceStack, String> existing() {
        return Commands.argument(ID, StringArgumentType.word())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                        current.get().holograms().stream().map(Holo::id), builder));
    }

    private int list(CommandContext<CommandSourceStack> context) {
        List<Holo> holograms = current.get().holograms();
        reply(context, holograms.size() + " holograms", false);
        holograms.forEach(holo -> reply(context, describe(holo), false));
        return holograms.size();
    }

    private int reload(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Config loaded = load();
        publish.accept(context.getSource().getServer(), loaded);
        reply(context, "Reloaded " + loaded.holograms().size() + " holograms", true);
        return 1;
    }

    private int create(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(context, ID);
        Holo created;
        try {
            created = Holo.create(id, player);
        } catch (IllegalArgumentException e) {
            throw INVALID.create(e.getMessage());
        }
        return edit(context, holograms -> add(holograms, created), "Created " + id);
    }

    private int move(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(context, ID);
        return edit(context, holograms -> {
            int index = indexOf(holograms, id);
            holograms.set(index, holograms.get(index).move(player));
        }, "Moved " + id);
    }

    private int remove(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        String id = StringArgumentType.getString(context, ID);
        return edit(context, holograms -> holograms.remove(indexOf(holograms, id)), "Removed " + id);
    }

    private int teleport(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        List<Holo> holograms = current.get().holograms();
        Holo holo = holograms.get(indexOf(holograms, StringArgumentType.getString(context, ID)));
        ServerLevel level = context.getSource().getServer().getLevel(
                ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(holo.dimension())));
        if (level == null) {
            throw NO_LEVEL.create(holo.dimension());
        }
        player.teleportTo(level, holo.x(), holo.y(), holo.z(), player.getYRot(), player.getXRot());
        reply(context, "Teleported to " + holo.id(), true);
        return 1;
    }

    // Starts from the file rather than from memory, so that hand edits that were not reloaded yet survive.
    private int edit(CommandContext<CommandSourceStack> context, Edit edit, String done)
            throws CommandSyntaxException {
        Config latest = load();
        List<Holo> holograms = new ArrayList<>(latest.holograms());
        edit.apply(holograms);
        Config next = new Config(latest.serverName(), List.copyOf(holograms));
        try {
            next.save(path);
        } catch (IOException e) {
            throw CONFIG.create(e.getMessage());
        }
        publish.accept(context.getSource().getServer(), next);
        reply(context, done, true);
        return 1;
    }

    private Config load() throws CommandSyntaxException {
        try {
            return Config.load(path);
        } catch (IOException e) {
            throw CONFIG.create(e.getMessage());
        }
    }

    static void add(List<Holo> holograms, Holo added) throws CommandSyntaxException {
        if (holograms.stream().anyMatch(holo -> holo.id().equals(added.id()))) {
            throw EXISTS.create(added.id());
        }
        holograms.add(added);
    }

    static int indexOf(List<Holo> holograms, String id) throws CommandSyntaxException {
        for (int index = 0; index < holograms.size(); index++) {
            if (holograms.get(index).id().equals(id)) {
                return index;
            }
        }
        throw UNKNOWN.create(id);
    }

    static String describe(Holo holo) {
        return String.format(Locale.ROOT, "%s: %s %.2f %.2f %.2f, %d lines", holo.id(), holo.dimension(),
                holo.x(), holo.y(), holo.z(), holo.lines().size());
    }

    private static void reply(CommandContext<CommandSourceStack> context, String text, boolean informAdmins) {
        context.getSource().sendSuccess(() -> Component.literal(text), informAdmins);
    }
}
