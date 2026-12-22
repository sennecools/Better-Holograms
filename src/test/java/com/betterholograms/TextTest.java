package com.betterholograms;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextTest {
    private record Run(String text, Integer color) {
    }

    private static List<Run> runs(Map<String, String> values, String... lines) {
        List<Run> runs = new ArrayList<>();
        Text.render(List.of(lines), values).visit((style, text) -> {
            TextColor color = style.getColor();
            runs.add(new Run(text, color == null ? null : color.getValue()));
            return Optional.empty();
        }, Style.EMPTY);
        return runs;
    }

    private static List<Run> runs(String... lines) {
        return runs(Map.of(), lines);
    }

    @Test
    void rendersNoLinesAsEmpty() {
        assertEquals(Component.empty(), Text.render(List.of(), Map.of()));
    }

    @Test
    void joinsLinesAndKeepsBlankOnes() {
        assertEquals("a\n\nb", Text.render(List.of("a", "", "b"), Map.of()).getString());
    }

    @Test
    void inlineColorAppliesUntilNextColor() {
        assertEquals(List.of(new Run("a", null), new Run("b", 0xFF0000), new Run("c", 0x00FF0A)),
                runs("a<#FF0000>b<#00ff0a>c"));
    }

    @Test
    void inlineColorResetsOnNextLine() {
        assertEquals(List.of(new Run("a", 0xFF0000), new Run("\n", null), new Run("b", null)),
                runs("<#FF0000>a", "b"));
    }

    @Test
    void gradientInterpolatesBetweenBothEnds() {
        assertEquals(List.of(new Run("a", 0x000000), new Run("b", 0x320032), new Run("c", 0x640064)),
                runs("<gradient:#000000:#640064>abc</gradient>"));
    }

    @Test
    void singleCharacterGradientUsesStartColor() {
        assertEquals(List.of(new Run("a", 0xFF0000)), runs("<gradient:#FF0000:#0000FF>a</gradient>"));
    }

    @Test
    void emptyGradientRendersNothing() {
        assertEquals(List.of(), runs("<gradient:#FF0000:#0000FF></gradient>"));
    }

    @Test
    void equalGradientColorsShareOneRun() {
        assertEquals(List.of(new Run("abc", 0xFF0000)), runs("<gradient:#FF0000:#FF0000>abc</gradient>"));
    }

    @Test
    void previousColorResumesAfterGradient() {
        assertEquals(List.of(new Run("x", 0x00FF00), new Run("a", 0xFF0000), new Run("b", 0x0000FF),
                        new Run("y", 0x00FF00)),
                runs("<#00FF00>x<gradient:#FF0000:#0000FF>ab</gradient>y"));
    }

    @Test
    void gradientIgnoresInlineColorsInside() {
        assertEquals(List.of(new Run("a", 0xFF0000), new Run("b", 0x0000FF)),
                runs("<gradient:#FF0000:#0000FF>a<#00FF00>b</gradient>"));
    }

    @Test
    void gradientKeepsUnicodeGraphemesWhole() {
        assertEquals(List.of(new Run("👨‍👩‍👧", 0xFF0000), new Run("e\u0301", 0x0000FF)),
                runs("<gradient:#FF0000:#0000FF>👨‍👩‍👧e\u0301</gradient>"));
    }

    @Test
    void malformedTagsStayVisible() {
        String text = "<#12345> <#GGGGGG> <gradient:#FF0000:#0000FF>open </gradient";
        assertEquals(List.of(new Run(text, null)), runs(text));
    }

    @Test
    void replacesKnownPlaceholdersAndKeepsUnknownOnes() {
        assertEquals(List.of(new Run("TPS 20.0/20.0 {nope} {}", null)),
                runs(Map.of("tps", "20.0"), "TPS {tps}/{tps} {nope} {}"));
    }

    @Test
    void gradientSpansExpandedPlaceholder() {
        assertEquals(List.of(new Run("a", 0x000000), new Run("b", 0x323232), new Run("c", 0x646464)),
                runs(Map.of("name", "bc"), "<gradient:#000000:#646464>a{name}</gradient>"));
    }

    @Test
    void placeholderValuesAreNeverParsed() {
        String value = "<#FF0000>$1\\{tps}</gradient>";
        assertEquals(List.of(new Run(value, null)), runs(Map.of("name", value, "tps", "20"), "{name}"));
    }

    @Test
    void placeholderValueCannotCloseGradient() {
        assertEquals(List.of(new Run("</gradient>b", 0xFF0000)),
                runs(Map.of("name", "</gradient>"), "<gradient:#FF0000:#FF0000>{name}b</gradient>"));
    }
}
