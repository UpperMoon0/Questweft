package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.*;
import dev.ftb.mods.ftblibrary.config.ui.EditStringConfigOverlay;
import dev.ftb.mods.ftblibrary.ui.*;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import net.minecraft.network.chat.Component;
import java.util.*;
import java.util.function.Supplier;

/** Retain FTB's editable text and cancel path for IDs a client doesn't know. */
final class SearchField extends StringConfig {
    record Choice(String id, String label) {}
    private final Supplier<List<Choice>> source;
    private final boolean members;

    SearchField(Supplier<List<Choice>> source, boolean members) {
        this.source = source;
        this.members = members;
    }

    static List<Choice> match(List<Choice> choices, String text, int limit) {
        String query = text.toLowerCase(Locale.ROOT).strip();
        return choices.stream().filter(c -> c.label().toLowerCase(Locale.ROOT).contains(query))
                .limit(limit).toList();
    }

    static SearchField recipes() {
        return new SearchField(() -> {
            var world = net.minecraft.client.Minecraft.getInstance().level;
            if (world == null) return List.of();
            return world.getRecipeManager().getRecipeIds().map(Object::toString).sorted()
                    .map(id -> new Choice(id, id)).toList();
        }, false);
    }

    @Override public void onClicked(Widget clicked, MouseButton button, ConfigCallback callback) {
        var options = source.get();
        if (options.isEmpty()) {
            super.onClicked(clicked, button, callback);
            return;
        }
        var panel = new Results(clicked, this, callback, options, members);
        clicked.getGui().pushModalPanel(panel);
        // Library 2001.2.13 clamps absolute positions against the editor's relative size.
        // Recenter after that clamp so long labels remain inside the actual viewport.
        panel.center();
    }

    private static final class Results extends EditStringConfigOverlay<String> {
        private final List<Choice> options;
        private final boolean members;
        private TextBox field;
        private String last, prefix;
        private List<Choice> visible = List.of();
        private static final int ROW = 14, LIMIT = 7;

        Results(Widget clicked, StringConfig value, ConfigCallback callback, List<Choice> options, boolean members) {
            super(clicked.getGui(), value, callback);
            this.options = options;
            this.members = members;
        }

        @Override public void alignWidgets() {
            var window = net.minecraft.client.Minecraft.getInstance().getWindow();
            width = Math.min(390, window.getGuiScaledWidth() - 12);
            super.alignWidgets();
            height += ROW * LIMIT + 4;
            center();
            field = (TextBox) getWidgets().stream().filter(TextBox.class::isInstance).findFirst().orElseThrow();
        }

        private void center() {
            var window = net.minecraft.client.Minecraft.getInstance().getWindow();
            setPos((window.getGuiScaledWidth() - width) / 2 - getGui().getX(),
                    (window.getGuiScaledHeight() - height) / 2 - getGui().getY());
        }

        private void refreshMatches() {
            String text = field.getText();
            if (text.equals(last)) return;
            last = text;
            int split = members ? Math.max(text.lastIndexOf(','), text.lastIndexOf(' ')) + 1 : 0;
            prefix = text.substring(0, split);
            visible = match(options, text.substring(split), LIMIT);
        }

        @Override public void drawBackground(net.minecraft.client.gui.GuiGraphics graphics, Theme theme,
                                             int x, int y, int w, int h) {
            super.drawBackground(graphics, theme, x, y, w, h);
            refreshMatches();
            for (int i = 0; i < visible.size(); i++) {
                String label = theme.trimStringToWidth(visible.get(i).label(), width - 10);
                theme.drawString(graphics, label, x + 4, y + 20 + i * ROW,
                        dev.ftb.mods.ftblibrary.icon.Color4I.WHITE, Theme.SHADOW);
            }
        }

        @Override public boolean mousePressed(MouseButton button) {
            refreshMatches();
            int y = getMouseY() - getY() - 18;
            if (button == MouseButton.LEFT && getMouseX() >= getX() && getMouseX() < getX() + width
                    && y >= 0 && y / ROW < visible.size()) {
                field.setText(prefix + visible.get(y / ROW).id() + (members ? " " : ""));
                field.setCursorPosition(field.getText().length());
                field.setSelectionPos(field.getText().length());
                field.setFocused(true);
                if (!members) field.onEnterPressed();
                return true;
            }
            return super.mousePressed(button);
        }
    }
}
