package com.betterholograms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.math.Transformation;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class DisplaysTest {
    private static final Holo HOLO = new Holo(
            "spawn", "minecraft:overworld", 1.5, 64, -2.5, 90, "vertical", 1.5F, 0x80112233, 320, true, true, List.of("a"));

    private final CompoundTag tag = Displays.properties(HOLO, Component.literal("Hello"), RegistryAccess.EMPTY);

    @Test
    void writesTextProperties() {
        assertEquals(
                Component.literal("Hello"),
                Component.Serializer.fromJson(tag.getString("text"), RegistryAccess.EMPTY));
        assertEquals(0x80112233, tag.getInt("background"));
        assertEquals(320, tag.getInt("line_width"));
        assertTrue(tag.getBoolean("see_through"));
        assertTrue(tag.getBoolean("shadow"));
    }

    @Test
    void writesFullBrightnessVanillaCanDecode() {
        assertEquals(
                Brightness.FULL_BRIGHT,
                Brightness.CODEC.parse(NbtOps.INSTANCE, tag.get("brightness")).getOrThrow());
    }

    @Test
    void writesTransformationAndBillboardVanillaCanDecode() {
        Transformation transformation = Transformation.EXTENDED_CODEC
                .parse(NbtOps.INSTANCE, tag.get("transformation"))
                .getOrThrow();
        assertEquals(new Vector3f(1.5F), transformation.getScale());
        assertEquals(new Vector3f(), transformation.getTranslation());
        assertEquals(
                Display.BillboardConstraints.VERTICAL,
                Display.BillboardConstraints.CODEC.parse(NbtOps.INSTANCE, tag.get("billboard")).getOrThrow());
    }
}
