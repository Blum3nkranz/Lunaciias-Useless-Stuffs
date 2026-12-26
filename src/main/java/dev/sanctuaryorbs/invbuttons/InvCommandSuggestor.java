package dev.sanctuaryorbs.invbuttons;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;

/** Brigadier command completion dropdown for the button command field. */
public final class InvCommandSuggestor {
    private static final int MAX_VISIBLE = 7;
    private static final int ENTRY_HEIGHT = 12;
    private static final int BACKGROUND_COLOR = 0xEE101218;
    private static final int BORDER_COLOR = 0xFF505050;
    private static final int TEXT_COLOR = 0xFFAAAAAA;
    private static final int SELECTED_COLOR = 0xFFFFFF55;
    private static final int HIGHLIGHT_COLOR = 0x60FFFFFF;

    private final Minecraft client;
    private final EditBox field;
    private CompletableFuture<Suggestions> pending;
    private String pendingInput = "";
    private List<Suggestion> entries = Collections.emptyList();
    private String entryInput = "";
    private int selectedIndex;
    private int firstVisible;
    private boolean visible;
    private boolean tabCycles;
    private boolean applying;
    private int windowX, windowY, windowW, windowH;

    public InvCommandSuggestor(Minecraft client, EditBox field) {
        this.client = client;
        this.field = field;
    }

    public void refresh() {
        if (applying) return;
        hide();
        ClientPacketListener connection = client == null ? null : client.getConnection();
        if (connection == null) return;
        String text = field.getValue();
        StringReader reader = new StringReader(text);
        if (!reader.canRead() || reader.peek() != '/') return;
        reader.skip();
        try {
            CommandDispatcher<ClientSuggestionProvider> dispatcher = connection.getCommands();
            ParseResults<ClientSuggestionProvider> parse =
                    dispatcher.parse(reader, connection.getSuggestionsProvider());
            pendingInput = text;
            pending = dispatcher.getCompletionSuggestions(parse, field.getCursorPosition());
        } catch (Exception e) {
            pending = null;
        }
    }

    public void hide() {
        pending = null;
        entries = Collections.emptyList();
        entryInput = "";
        selectedIndex = 0;
        firstVisible = 0;
        visible = false;
        tabCycles = false;
        field.setSuggestion(null);
    }

    public boolean isOpen() {
        return visible && !entries.isEmpty();
    }

    private void pollPending() {
        if (pending == null || !pending.isDone()) return;
        Suggestions result = null;
        try {
            result = pending.join();
        } catch (Exception ignored) {
        }
        pending = null;
        if (result == null || result.isEmpty() || !field.getValue().equals(pendingInput)) {
            entries = Collections.emptyList();
            visible = false;
            field.setSuggestion(null);
            return;
        }
        entries = result.getList();
        entryInput = pendingInput;
        selectedIndex = 0;
        firstVisible = 0;
        visible = true;
        tabCycles = entries.size() > 1;
        updateGhostText();
    }

    private void updateGhostText() {
        if (!isOpen()) {
            field.setSuggestion(null);
            return;
        }
        String text = field.getValue();
        String completed = entries.get(selectedIndex).apply(entryInput);
        field.setSuggestion(
                completed.startsWith(text) && completed.length() > text.length()
                        ? completed.substring(text.length())
                        : null);
    }

    private void cycle(int delta) {
        if (entries.isEmpty()) return;
        selectedIndex = Math.floorMod(selectedIndex + delta, entries.size());
        if (selectedIndex < firstVisible) firstVisible = selectedIndex;
        else if (selectedIndex >= firstVisible + MAX_VISIBLE)
            firstVisible = selectedIndex - MAX_VISIBLE + 1;
        tabCycles = false;
        updateGhostText();
    }

    private boolean applySelected() {
        if (!isOpen()) return false;
        String completed = entries.get(selectedIndex).apply(entryInput);
        applying = true;
        try {
            field.setValue(completed);
            field.moveCursorToEnd(false);
        } finally {
            applying = false;
        }
        hide();
        refresh();
        return true;
    }

    public boolean keyPressed(KeyEvent input) {
        if (!field.isFocused()) return false;
        pollPending();
        if (!isOpen()) return false;
        int key = input.key();
        if (key == InputConstants.KEY_TAB) {
            if (tabCycles && entries.size() > 1) cycle(input.hasShiftDown() ? -1 : 1);
            return applySelected();
        }
        if (key == InputConstants.KEY_UP) {
            cycle(-1);
            return true;
        }
        if (key == InputConstants.KEY_DOWN) {
            cycle(1);
            return true;
        }
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER)
            return applySelected();
        if (key == InputConstants.KEY_ESCAPE) {
            hide();
            return true;
        }
        return false;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        pollPending();
        if (!field.isFocused() || !isOpen() || !isOverWindow(mouseX, mouseY)) return false;
        int row = (int) ((mouseY - windowY) / ENTRY_HEIGHT) + firstVisible;
        if (row >= 0 && row < entries.size()) {
            selectedIndex = row;
            return applySelected();
        }
        return true;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!field.isFocused() || !isOpen() || !isOverWindow(mouseX, mouseY)) return false;
        int maxFirst = Math.max(0, entries.size() - MAX_VISIBLE);
        firstVisible = Math.clamp(firstVisible - (int) Math.signum(amount), 0, maxFirst);
        return true;
    }

    private boolean isOverWindow(double mouseX, double mouseY) {
        return mouseX >= windowX
                && mouseX <= windowX + windowW
                && mouseY >= windowY
                && mouseY <= windowY + windowH;
    }

    public void render(
            GuiGraphicsExtractor g, int mouseX, int mouseY, int screenWidth, int screenHeight) {
        if (!field.isFocused()) {
            hide();
            return;
        }
        pollPending();
        if (!isOpen()) return;
        Font font = client.font;
        int count = Math.min(MAX_VISIBLE, entries.size());
        int maxW = Math.max(field.getWidth(), 80);
        for (int i = 0; i < count; i++) {
            String text = entries.get(firstVisible + i).getText();
            maxW = Math.max(maxW, font.width(text) + 10);
        }
        windowW = Math.min(maxW, Math.max(80, screenWidth - 8));
        windowH = count * ENTRY_HEIGHT + 2;
        windowX = Math.clamp(field.getX(), 4, Math.max(4, screenWidth - windowW - 4));
        int belowY = field.getY() + field.getHeight() + 2;
        windowY =
                (belowY + windowH <= screenHeight - 4)
                        ? belowY
                        : Math.max(4, field.getY() - windowH - 2);

        g.fill(windowX, windowY, windowX + windowW, windowY + windowH, BACKGROUND_COLOR);
        drawBorder(g, windowX, windowY, windowW, windowH, BORDER_COLOR);
        for (int i = 0; i < count; i++) {
            int idx = firstVisible + i;
            int ry = windowY + 1 + i * ENTRY_HEIGHT;
            boolean hovered =
                    isOverWindow(mouseX, mouseY) && mouseY >= ry && mouseY < ry + ENTRY_HEIGHT;
            if (hovered || idx == selectedIndex) {
                if (hovered) selectedIndex = idx;
                g.fill(windowX + 1, ry, windowX + windowW - 1, ry + ENTRY_HEIGHT, HIGHLIGHT_COLOR);
            }
            String text = font.plainSubstrByWidth(entries.get(idx).getText(), windowW - 8);
            g.text(
                    font,
                    text,
                    windowX + 4,
                    ry + 2,
                    idx == selectedIndex ? SELECTED_COLOR : TEXT_COLOR,
                    true);
        }
    }

    private static void drawBorder(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }
}
