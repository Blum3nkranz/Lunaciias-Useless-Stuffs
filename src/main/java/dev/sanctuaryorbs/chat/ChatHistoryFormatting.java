package dev.sanctuaryorbs.chat;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/** Decode preserved Minecraft formatting; old logs without colour data cannot recover it. */
public final class ChatHistoryFormatting {
    private ChatHistoryFormatting() {}

    public static Component parse(String value, Style base) {
        var out = Component.empty();
        var text = new StringBuilder();
        Style style = base;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c != '§' || i + 1 >= value.length()) {
                text.append(c);
                continue;
            }
            char code = Character.toLowerCase(value.charAt(i + 1));
            Style next = null;
            int length = 2;
            if (code == 'x' && i + 13 < value.length()) {
                var hex = new StringBuilder();
                for (int n = 0; n < 6; n++) {
                    int at = i + 2 + n * 2;
                    if (value.charAt(at) != '§' || Character.digit(value.charAt(at + 1), 16) < 0)
                        break;
                    hex.append(value.charAt(at + 1));
                }
                if (hex.length() == 6) {
                    next = Style.EMPTY.withColor(Integer.parseInt(hex.toString(), 16));
                    length = 14;
                }
            } else if (code == '#' && i + 7 < value.length()) {
                String hex = value.substring(i + 2, i + 8);
                if (hex.matches("[0-9a-fA-F]{6}")) {
                    next = Style.EMPTY.withColor(Integer.parseInt(hex, 16));
                    length = 8;
                }
            } else {
                var format = ChatFormatting.getByCode(code);
                if (format != null)
                    next =
                            format == ChatFormatting.RESET
                                    ? Style.EMPTY
                                    : format.ordinal() < 16
                                            ? Style.EMPTY.withColor(format)
                                            : style.applyFormat(format);
            }
            if (next == null) {
                text.append(c);
                continue;
            }
            if (!text.isEmpty()) {
                out.append(Component.literal(text.toString()).withStyle(style));
                text.setLength(0);
            }
            style = next;
            i += length - 1;
        }
        if (!text.isEmpty()) out.append(Component.literal(text.toString()).withStyle(style));
        return out;
    }
}
