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

    // Preserve completed member IDs, leaving the entire free-text query for title search.
    private static final java.util.regex.Pattern MEMBER = java.util.regex.Pattern.compile(
            "\\G[,\\s]*([A-Fa-f0-9]{1,16})[,\\s]+");

    static String memberPrefix(String text) {
        var matcher = MEMBER.matcher(text);
        int end = 0;
        while (matcher.find()) end = matcher.end();
        return text.substring(0, end);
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
        if (!members && options.isEmpty()) {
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
        private final StringConfig value;
        private final ConfigCallback callback;
        private TextBox field;
        private int pointerX, pointerY;
        private String last, prefix;
        private List<Choice> visible = List.of();
        private static final int ROW = 14, LIMIT = 7;

        Results(Widget clicked, StringConfig value, ConfigCallback callback, List<Choice> options, boolean members) {
            super(clicked.getGui(), value, callback);
            this.options = options;
            this.value = value;
            this.callback = callback;
            this.members = members;
        }

        @Override public void alignWidgets() {
            var window = net.minecraft.client.Minecraft.getInstance().getWindow();
            width = Math.min(390, window.getGuiScaledWidth() - 12);
            super.alignWidgets();
            height += ROW * LIMIT + 4;
            center();
            boolean first = field == null;
            field = (TextBox) getWidgets().stream().filter(TextBox.class::isInstance).findFirst().orElseThrow();
            if (members && first) {
                // 64 full IDs plus separators exceed the library default of 1024.
                field.setMaxLength(2048);
                field.setText(value.getValue());
                field.moveCursorToEnd(false);
            }
        }

        @Override public void updateMouseOver(int x, int y) {
            // FTB forwards click coordinates here before refreshing its render-time mouse fields.
            pointerX = x;
            pointerY = y;
            super.updateMouseOver(x, y);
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
            prefix = members ? memberPrefix(text) : "";
            var candidates = options;
            if (!prefix.isBlank()) {
                var used = new HashSet<Long>();
                var matcher = MEMBER.matcher(prefix);
                while (matcher.find()) used.add(Long.parseUnsignedLong(matcher.group(1), 16));
                candidates = used.size() >= 64 ? List.of() : options.stream()
                        .filter(c -> !used.contains(Long.parseUnsignedLong(c.id(), 16))).toList();
            }
            visible = match(candidates, text.substring(prefix.length()), LIMIT);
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
            int y = pointerY - getY() - 18;
            if (button == MouseButton.LEFT && pointerX >= getX() && pointerX < getX() + width
                    && y >= 0 && y / ROW < visible.size()) {
                String id = visible.get(y / ROW).id();
                if (!members) {
                    // A result click commits the selected ID, even while the text field has a partial query.
                    value.setCurrentValue(id);
                    callback.save(true);
                    getGui().popModalPanel();
                    return true;
                }
                field.setText(prefix + id + " ");
                field.setCursorPosition(field.getText().length());
                field.setSelectionPos(field.getText().length());
                field.setFocused(true);
                return true;
            }
            return super.mousePressed(button);
        }
    }
}
