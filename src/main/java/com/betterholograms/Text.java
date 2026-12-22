package com.betterholograms;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FastColor;

import java.util.List;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Text {
    private static final String HEX = "#([0-9a-fA-F]{6})";
    private static final Pattern COLOR = Pattern.compile("<" + HEX + ">");
    private static final Pattern TAG = Pattern.compile(
            "<gradient:" + HEX + ":" + HEX + ">(.*?)</gradient>|" + COLOR.pattern(), Pattern.DOTALL);
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^{}]+)}");
    private static final Pattern GRAPHEME = Pattern.compile("\\X");

    private Text() {
    }

    public static Component render(List<String> lines, Map<String, String> values) {
        MutableComponent result = Component.empty();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                result.append("\n");
            }
            appendLine(result, lines.get(i), values);
        }
        return result;
    }

    private static void appendLine(MutableComponent out, String line, Map<String, String> values) {
        Style style = Style.EMPTY;
        Matcher tag = TAG.matcher(line);
        int position = 0;
        while (tag.find()) {
            append(out, expand(line.substring(position, tag.start()), values), style);
            if (tag.group(4) != null) {
                style = Style.EMPTY.withColor(parseHex(tag.group(4)));
            } else {
                String body = COLOR.matcher(tag.group(3)).replaceAll("");
                appendGradient(out, expand(body, values), parseHex(tag.group(1)), parseHex(tag.group(2)));
            }
            position = tag.end();
        }
        append(out, expand(line.substring(position), values), style);
    }

    // Runs after tag parsing so that markup inside values stays literal.
    private static String expand(String text, Map<String, String> values) {
        return PLACEHOLDER.matcher(text).replaceAll(match -> {
            String value = values.get(match.group(1));
            return Matcher.quoteReplacement(value == null ? match.group() : value);
        });
    }

    private static void appendGradient(MutableComponent out, String text, int from, int to) {
        List<String> graphemes = GRAPHEME.matcher(text).results().map(MatchResult::group).toList();
        int last = Math.max(1, graphemes.size() - 1);
        StringBuilder run = new StringBuilder();
        int runColor = from;
        for (int i = 0; i < graphemes.size(); i++) {
            int color = mix(from, to, (double) i / last);
            if (color != runColor) {
                append(out, run.toString(), Style.EMPTY.withColor(runColor));
                run.setLength(0);
                runColor = color;
            }
            run.append(graphemes.get(i));
        }
        append(out, run.toString(), Style.EMPTY.withColor(runColor));
    }

    private static void append(MutableComponent out, String text, Style style) {
        if (!text.isEmpty()) {
            out.append(Component.literal(text).withStyle(style));
        }
    }

    private static int mix(int from, int to, double progress) {
        return FastColor.ARGB32.color(0,
                mixChannel(FastColor.ARGB32.red(from), FastColor.ARGB32.red(to), progress),
                mixChannel(FastColor.ARGB32.green(from), FastColor.ARGB32.green(to), progress),
                mixChannel(FastColor.ARGB32.blue(from), FastColor.ARGB32.blue(to), progress));
    }

    private static int mixChannel(int from, int to, double progress) {
        return (int) Math.round(from + (to - from) * progress);
    }

    private static int parseHex(String hex) {
        return Integer.parseInt(hex, 16);
    }
}
