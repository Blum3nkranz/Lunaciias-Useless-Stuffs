package dev.sanctuaryorbs.hud;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.StringDecomposer;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.*;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.ui.FontSizing;

/** Display-only transformations. Server scores/teams remain intact for other modules. */
public final class ScoreboardDisplay {
    private static final Pattern HEADER =
            Pattern.compile(
                    "(?<![A-Za-z0-9/])(\\d{1,2}/\\d{1,2}/\\d{2,4})(?:\\s*((?:mini|mega|m)\\d+[A-Za-z0-9-]*))?(?![A-Za-z0-9/])",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern USER_CODES = Pattern.compile("(?i)&([0-9a-fk-or])");
    private static final Pattern GRADIENT =
            Pattern.compile(
                    "<gradient:((?:#[0-9a-f]{6}:)+#[0-9a-f]{6})>(.*?)</gradient>",
                    Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern GRAPHEME = Pattern.compile("\\X");
    private static final Comparator<PlayerScoreEntry> SCORE_ORDER =
            Comparator.comparingInt(PlayerScoreEntry::value)
                    .reversed()
                    .thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER);
    private static final ArrayList<PlayerScoreEntry> SCRATCH_ENTRIES = new ArrayList<>();
    private static CachedFrame cachedFrame;

    public record Row(Component name, Component score) {}

    private record CachedRow(Component name, Component score, int scoreWidth) {}

    private record RowSignature(
            String owner,
            int value,
            Component ownerName,
            PlayerTeam team,
            Component prefix,
            Component suffix,
            Object color,
            NumberFormat format) {
        static RowSignature capture(PlayerScoreEntry s, PlayerTeam team) {
            return new RowSignature(
                    s.owner(),
                    s.value(),
                    s.ownerName().copy(),
                    team,
                    team == null ? null : team.getPlayerPrefix().copy(),
                    team == null ? null : team.getPlayerSuffix().copy(),
                    team == null ? null : team.getColor(),
                    s.numberFormatOverride());
        }

        boolean matches(PlayerScoreEntry s, PlayerTeam t) {
            return value == s.value()
                    && team == t
                    && owner.equals(s.owner())
                    && Objects.equals(ownerName, s.ownerName())
                    && Objects.equals(format, s.numberFormatOverride())
                    && (t == null
                            || (Objects.equals(prefix, t.getPlayerPrefix())
                                    && Objects.equals(suffix, t.getPlayerSuffix())
                                    && Objects.equals(color, t.getColor())));
        }
    }

    private record CachedFrame(
            Objective objective,
            Component rawDisplayName,
            NumberFormat objectiveFormat,
            long fontRevision,
            Font font,
            boolean hideDate,
            boolean hideServerId,
            boolean replaceIp,
            String serverIp,
            boolean replaceTitle,
            String customTitle,
            List<RowSignature> signatures,
            Component title,
            int titleWidth,
            int maxWidth,
            List<CachedRow> rows) {
        boolean matches(
                Objective obj,
                Component displayName,
                NumberFormat objFormat,
                long rev,
                Font f,
                ScoreboardConfig c,
                Scoreboard board,
                List<PlayerScoreEntry> entries,
                int count) {
            if (objective != obj
                    || font != f
                    || fontRevision != rev
                    || hideDate != c.hideDate
                    || hideServerId != c.hideServerId
                    || replaceIp != c.replaceIp
                    || replaceTitle != c.replaceTitle
                    || signatures.size() != count
                    || !Objects.equals(serverIp, c.serverIp)
                    || !Objects.equals(customTitle, c.customTitle)
                    || !Objects.equals(objectiveFormat, objFormat)
                    || !Objects.equals(rawDisplayName, displayName)) return false;
            for (int i = 0; i < count; i++) {
                var s = entries.get(i);
                if (!signatures.get(i).matches(s, board.getPlayersTeam(s.owner()))) return false;
            }
            return true;
        }
    }

    private static boolean isFormatCode(char c) {
        return (c >= '0' && c <= '9')
                || (c >= 'a' && c <= 'f')
                || (c >= 'A' && c <= 'F')
                || (c >= 'k' && c <= 'o')
                || (c >= 'K' && c <= 'O')
                || c == 'r'
                || c == 'R'
                || c == 'x'
                || c == 'X';
    }

    // Compare the visible protocol text, tolerating invisible scoreboard entry identifiers.
    // Keep the original Component (including styles) for every untouched row.
    static String matchingText(Component original) {
        String text = original.getString();
        int len = text.length();
        var result = new StringBuilder(len);
        for (int i = 0; i < len; ) {
            char ch = text.charAt(i);
            if (ch == '§' && i + 1 < len && isFormatCode(text.charAt(i + 1))) {
                i += 2;
                continue;
            }
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) result.append(' ');
            else if (!Character.isISOControl(cp)
                    && Character.getType(cp) != Character.FORMAT
                    && Character.getType(cp) != Character.PRIVATE_USE) result.appendCodePoint(cp);
        }
        return result.toString().strip();
    }

    public static Component transform(
            Component original, boolean first, boolean last, ScoreboardConfig c) {
        if (last && c.replaceIp)
            return c.serverIp.isEmpty() ? null : formatted(c.serverIp, ChatFormatting.YELLOW);
        String text = matchingText(original);
        var header = HEADER.matcher(text);
        if (header.find() && (c.hideDate || c.hideServerId)) {
            String date = c.hideDate ? "" : header.group(1),
                    server = c.hideServerId || header.group(2) == null ? "" : header.group(2);
            String result = (date + " " + server).strip();
            return result.isEmpty()
                    ? null
                    : Component.literal(result).withStyle(ChatFormatting.GRAY);
        }
        return original;
    }

    private record Glyph(int cp, Style style) {}

    private record CachedText(String source, Component rendered) {}

    private static final Map<ChatFormatting, CachedText> TEXT_CACHE =
            new EnumMap<>(ChatFormatting.class);

    /** Gradient tags affect visible characters only; existing legacy formatting stays supported. */
    public static Component formatted(String text, ChatFormatting defaultColor) {
        var cached = TEXT_CACHE.get(defaultColor);
        if (cached != null && cached.source.equals(text)) return cached.rendered;
        var result = Component.empty();
        var base = Style.EMPTY.applyFormat(defaultColor);
        var current = new Style[] {base};
        var matcher = GRADIENT.matcher(text);
        int end = 0;
        while (matcher.find()) {
            appendText(result, text.substring(end, matcher.start()), base, current, null);
            int[] colors =
                    Arrays.stream(matcher.group(1).split(":"))
                            .mapToInt(c -> Integer.parseInt(c.substring(1), 16))
                            .toArray();
            appendText(result, matcher.group(2), base, current, colors);
            end = matcher.end();
        }
        appendText(result, text.substring(end), base, current, null);
        TEXT_CACHE.put(defaultColor, new CachedText(text, result));
        return result;
    }

    private static void appendText(
            net.minecraft.network.chat.MutableComponent result,
            String text,
            Style base,
            Style[] current,
            int[] colors) {
        var glyphs = new ArrayList<Glyph>();
        var visible = new StringBuilder();
        String source = USER_CODES.matcher(text).replaceAll("§$1");
        // A discarded final sentinel captures trailing format codes even in an empty span.
        StringDecomposer.iterateFormatted(
                source + "\0",
                0,
                current[0],
                base,
                (index, style, cp) -> {
                    current[0] = style;
                    if (index == source.length()) return true;
                    glyphs.add(new Glyph(cp, style));
                    visible.appendCodePoint(cp);
                    current[0] = style;
                    return true;
                });
        var ends = new ArrayList<Integer>();
        if (colors != null) {
            var matcher = GRAPHEME.matcher(visible);
            while (matcher.find()) ends.add(matcher.end());
        }
        var run = new StringBuilder();
        Style runStyle = null;
        int offset = 0, cluster = 0;
        for (var glyph : glyphs) {
            var style = glyph.style;
            if (colors != null) {
                while (cluster + 1 < ends.size() && offset >= ends.get(cluster)) cluster++;
                double position =
                        ends.size() < 2 ? 0 : cluster * (colors.length - 1d) / (ends.size() - 1);
                int stop = Math.min(colors.length - 2, (int) position);
                style = style.withColor(blend(colors[stop], colors[stop + 1], position - stop));
            }
            if (runStyle != null && !runStyle.equals(style)) {
                result.append(Component.literal(run.toString()).setStyle(runStyle));
                run.setLength(0);
            }
            runStyle = style;
            run.appendCodePoint(glyph.cp);
            offset += Character.charCount(glyph.cp);
        }
        if (!run.isEmpty()) result.append(Component.literal(run.toString()).setStyle(runStyle));
    }

    private static int blend(int a, int b, double t) {
        int color = 0;
        for (int shift : new int[] {16, 8, 0}) {
            int first = (a >> shift) & 255, last = (b >> shift) & 255;
            color |= (int) Math.round(first + (last - first) * t) << shift;
        }
        return color;
    }

    public static Component title(Component original, ScoreboardConfig c) {
        return c.replaceTitle ? formatted(c.customTitle, ChatFormatting.WHITE) : original;
    }

    public static List<Row> transformRows(List<Row> original, ScoreboardConfig config) {
        if (!config.enabled) return original;
        int footer = -1;
        for (int i = original.size() - 1; i >= 0; i--) {
            var row = original.get(i);
            if (!matchingText(row.name).isEmpty() || !matchingText(row.score).isEmpty()) {
                footer = i;
                break;
            }
        }
        var result = new ArrayList<Row>(original.size());
        for (int i = 0; i < original.size(); i++) {
            var row = original.get(i);
            boolean replaceFooter = config.replaceIp && i == footer;
            Component name = transform(row.name, i == 0, replaceFooter, config);
            // Some protocols put footer text in the score column. Replace the whole row.
            if (name != null)
                result.add(new Row(name, replaceFooter ? Component.empty() : row.score));
        }
        return result;
    }

    public static List<Row> rows(Objective objective, ScoreboardConfig config) {
        var board = objective.getScoreboard();
        var format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
        SCRATCH_ENTRIES.clear();
        for (var s : board.listPlayerScores(objective)) if (!s.isHidden()) SCRATCH_ENTRIES.add(s);
        SCRATCH_ENTRIES.sort(SCORE_ORDER);
        int count = Math.min(15, SCRATCH_ENTRIES.size());
        var original = new ArrayList<Row>(count);
        for (int i = 0; i < count; i++) {
            var s = SCRATCH_ENTRIES.get(i);
            original.add(
                    new Row(
                            PlayerTeam.formatNameForTeam(
                                    board.getPlayersTeam(s.owner()), s.ownerName()),
                            s.formatValue(format)));
        }
        return transformRows(original, config);
    }

    public static boolean render(GuiGraphicsExtractor g, Objective objective) {
        var mc = Minecraft.getInstance();
        var config = OrbHudClient.config.scoreboard;
        var rawDisplayName = objective.getDisplayName();
        if (!config.enabled
                || !SkyblockContext.hasSkyblockSidebar(true, rawDisplayName.getString()))
            return false;
        var board = objective.getScoreboard();
        var format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
        SCRATCH_ENTRIES.clear();
        for (var s : board.listPlayerScores(objective)) if (!s.isHidden()) SCRATCH_ENTRIES.add(s);
        SCRATCH_ENTRIES.sort(SCORE_ORDER);
        int count = Math.min(15, SCRATCH_ENTRIES.size());
        var font = mc.font;
        long rev = FontSizing.revision();
        CachedFrame frame = cachedFrame;
        if (frame == null
                || !frame.matches(
                        objective,
                        rawDisplayName,
                        format,
                        rev,
                        font,
                        config,
                        board,
                        SCRATCH_ENTRIES,
                        count)) {
            var signatures = new ArrayList<RowSignature>(count);
            var original = new ArrayList<Row>(count);
            for (int i = 0; i < count; i++) {
                var s = SCRATCH_ENTRIES.get(i);
                var team = board.getPlayersTeam(s.owner());
                signatures.add(RowSignature.capture(s, team));
                original.add(
                        new Row(
                                PlayerTeam.formatNameForTeam(team, s.ownerName()),
                                s.formatValue(format)));
            }
            var transformed = transformRows(original, config);
            var title = title(rawDisplayName, config);
            int titleWidth = font.width(title), separator = font.width(": "), w = titleWidth;
            var cachedRows = new ArrayList<CachedRow>(transformed.size());
            for (var row : transformed) {
                int sw = font.width(row.score);
                w = Math.max(w, font.width(row.name) + (sw > 0 ? separator + sw : 0));
                cachedRows.add(new CachedRow(row.name, row.score, sw));
            }
            frame =
                    new CachedFrame(
                            objective,
                            rawDisplayName.copy(),
                            format,
                            rev,
                            font,
                            config.hideDate,
                            config.hideServerId,
                            config.replaceIp,
                            config.serverIp,
                            config.replaceTitle,
                            config.customTitle,
                            signatures,
                            title,
                            titleWidth,
                            w,
                            cachedRows);
            cachedFrame = frame;
        }
        var rows = frame.rows;
        int w = frame.maxWidth;
        int line = 9,
                bottom = g.guiHeight() / 2 + rows.size() * line / 3,
                left = g.guiWidth() - w - 3,
                right = g.guiWidth() - 1;
        int top = bottom - rows.size() * line;
        int background = mc.options.getBackgroundColor(.3f),
                header = mc.options.getBackgroundColor(.4f);
        g.fill(left - 2, top - line - 1, right, top - 1, header);
        g.fill(left - 2, top - 1, right, bottom, background);
        g.text(font, frame.title, left + (w - frame.titleWidth) / 2, top - line, 0xffffffff, false);
        for (int i = 0, n = rows.size(); i < n; i++) {
            var row = rows.get(i);
            int y = top + i * line;
            g.text(font, row.name, left, y, 0xffffffff, false);
            g.text(font, row.score, right - row.scoreWidth, y, 0xffffffff, false);
        }
        return true;
    }

    private ScoreboardDisplay() {}
}
