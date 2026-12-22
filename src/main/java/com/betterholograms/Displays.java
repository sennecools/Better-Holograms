package com.betterholograms;

import com.mojang.logging.LogUtils;
import com.mojang.math.Transformation;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.joml.Vector3f;
import org.slf4j.Logger;

/**
 * Keeps one text display per hologram in loaded chunks; server thread only.
 *
 * <p>Height anchor: {@code y} is the bottom edge of the text block, which grows upwards by
 * {@code 0.25 * scale} blocks per rendered line, wrapped lines included; {@code x}/{@code z} are its centre.
 */
public final class Displays {
    static final String TAG = "betterholograms";
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Map<String, Display.TextDisplay> shown = new HashMap<>();
    private final Set<String> missingDimensions = new HashSet<>();

    /** Creates, updates and removes displays to match the config, without loading chunks. */
    public void refresh(MinecraftServer server, Config config, Map<String, String> values) {
        Map<String, Holo> wanted = new LinkedHashMap<>();
        config.holograms().forEach(holo -> wanted.put(holo.id(), holo));

        shown.entrySet().removeIf(entry -> {
            if (wanted.containsKey(entry.getKey())) {
                return false;
            }
            entry.getValue().discard();
            return true;
        });
        wanted.values().forEach(holo -> show(server, holo, Text.render(holo.lines(), values)));
        discardStale(server);
    }

    /** Removes every display; call on server stopping, before levels are saved; reload only needs refresh. */
    public void clear(MinecraftServer server) {
        shown.values().forEach(Display.TextDisplay::discard);
        shown.clear();
        missingDimensions.clear();
        discardStale(server);
    }

    /** Re-adopts our display when its chunk loads again and rejects every other tagged one. */
    public void joined(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()
                || !(event.getEntity() instanceof Display.TextDisplay display)
                || !isStale(display)) {
            return;
        }
        for (Map.Entry<String, Display.TextDisplay> entry : shown.entrySet()) {
            if (entry.getValue().isRemoved() && entry.getValue().getUUID().equals(display.getUUID())) {
                entry.setValue(display);
                return;
            }
        }
        event.setCanceled(true);
    }

    private void show(MinecraftServer server, Holo holo, Component text) {
        ServerLevel level = level(server, holo);
        Vec3 position = new Vec3(holo.x(), holo.y(), holo.z());
        Display.TextDisplay current = shown.get(holo.id());
        if (current != null && (current.level() != level || !current.position().equals(position))) {
            current.discard();
            shown.remove(holo.id());
            current = null;
        }
        if (level == null || !isLoaded(level, position)) {
            return;
        }
        if (current != null && !current.isRemoved()) {
            apply(current, holo, text);
            return;
        }

        Display.TextDisplay created = new Display.TextDisplay(EntityType.TEXT_DISPLAY, level);
        created.addTag(TAG);
        created.setPos(position);
        apply(created, holo, text);
        // Registered first so that joined() recognises it.
        shown.put(holo.id(), created);
        if (!level.addFreshEntity(created)) {
            shown.remove(holo.id());
        }
    }

    private static void apply(Display.TextDisplay display, Holo holo, Component text) {
        display.setYRot(holo.yaw());
        CompoundTag tag = display.saveWithoutId(new CompoundTag());
        display.load(tag.merge(properties(holo, text, display.registryAccess())));
    }

    private ServerLevel level(MinecraftServer server, Holo holo) {
        ResourceLocation id = ResourceLocation.tryParse(holo.dimension());
        ServerLevel level = id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (level == null && missingDimensions.add(holo.dimension())) {
            LOGGER.warn("Hologram {} uses unknown dimension {}", holo.id(), holo.dimension());
        }
        return level;
    }

    private static boolean isLoaded(ServerLevel level, Vec3 position) {
        ChunkPos chunk = new ChunkPos(BlockPos.containing(position));
        return level.hasChunk(chunk.x, chunk.z) && level.areEntitiesLoaded(chunk.toLong());
    }

    private void discardStale(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            level.getEntities(EntityType.TEXT_DISPLAY, this::isStale).forEach(Display.TextDisplay::discard);
        }
    }

    private boolean isStale(Display.TextDisplay display) {
        return display.getTags().contains(TAG) && !shown.containsValue(display);
    }

    static CompoundTag properties(Holo holo, Component text, HolderLookup.Provider registries) {
        Transformation transformation =
                new Transformation(null, null, new Vector3f(holo.scale()), null);
        CompoundTag tag = new CompoundTag();
        tag.put("transformation", Transformation.EXTENDED_CODEC
                .encodeStart(NbtOps.INSTANCE, transformation)
                .getOrThrow());
        tag.putString("billboard", holo.billboard());
        tag.putString("text", Component.Serializer.toJson(text, registries));
        tag.putInt("background", holo.background());
        tag.putInt("line_width", holo.lineWidth());
        tag.putBoolean("see_through", holo.seeThrough());
        tag.putBoolean("shadow", holo.shadow());
        tag.put("brightness", Brightness.CODEC
                .encodeStart(NbtOps.INSTANCE, Brightness.FULL_BRIGHT)
                .getOrThrow());
        tag.putString("alignment", "center");
        return tag;
    }
}
