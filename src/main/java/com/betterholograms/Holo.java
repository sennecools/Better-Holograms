package com.betterholograms;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public record Holo(
        String id,
        String dimension,
        double x,
        double y,
        double z,
        float yaw,
        String billboard,
        float scale,
        int background,
        int lineWidth,
        boolean seeThrough,
        boolean shadow,
        List<String> lines) {
    static final String DEFAULT_BILLBOARD = "center";
    static final float DEFAULT_SCALE = 1;
    static final int DEFAULT_BACKGROUND = 0x40000000;
    static final int DEFAULT_LINE_WIDTH = 200;
    static final boolean DEFAULT_SHADOW = true;

    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_.+-]{1,64}");
    private static final Set<String> BILLBOARDS = Set.of("fixed", "vertical", "horizontal", "center");
    private static final double MAX_HORIZONTAL = 30_000_000;
    private static final double MAX_VERTICAL = 20_000_000;

    public Holo {
        require(id != null && ID.matcher(id).matches(), "id must be 1-64 characters from A-Z a-z 0-9 _ . + -");
        ResourceLocation location = dimension == null || dimension.isBlank() ? null : ResourceLocation.tryParse(dimension);
        require(location != null, "dimension must be a valid id such as minecraft:overworld");
        dimension = location.toString();
        require(Math.abs(x) <= MAX_HORIZONTAL, "x is out of range");
        require(Math.abs(y) <= MAX_VERTICAL, "y is out of range");
        require(Math.abs(z) <= MAX_HORIZONTAL, "z is out of range");
        require(Float.isFinite(yaw), "yaw must be a finite number");
        billboard = billboard == null ? "" : billboard.toLowerCase(Locale.ROOT);
        require(BILLBOARDS.contains(billboard), "billboard must be fixed, vertical, horizontal or center");
        require(Float.isFinite(scale) && scale > 0, "scale must be greater than 0");
        require(lineWidth > 0, "lineWidth must be greater than 0");
        require(lines != null && lines.stream().allMatch(Objects::nonNull), "lines must be a list of text");
        lines = List.copyOf(lines);
    }

    public static Holo create(String id, ServerPlayer player) {
        return new Holo(id, dimension(player), player.getX(), player.getEyeY(), player.getZ(), player.getYRot() + 180,
                DEFAULT_BILLBOARD, DEFAULT_SCALE, DEFAULT_BACKGROUND, DEFAULT_LINE_WIDTH, false, DEFAULT_SHADOW,
                List.of(id));
    }

    public Holo move(ServerPlayer player) {
        return new Holo(id, dimension(player), player.getX(), player.getEyeY(), player.getZ(), yaw,
                billboard, scale, background, lineWidth, seeThrough, shadow, lines);
    }

    private static String dimension(ServerPlayer player) {
        return player.level().dimension().location().toString();
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new IllegalArgumentException(message);
        }
    }
}
