package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftblibrary.client.config.ConfigCallback;
import dev.ftb.mods.ftblibrary.client.config.gui.EditStringConfigOverlay;
import dev.ftb.mods.ftblibrary.client.gui.widget.Widget;
import dev.ftb.mods.ftblibrary.client.gui.theme.Theme;
import dev.ftb.mods.ftblibrary.client.gui.input.MouseButton;
import dev.ftb.mods.ftblibrary.client.config.editable.*;
import net.minecraft.network.chat.Component;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import java.util.function.Consumer;

/** Native selection action. An untouched empty picker never clears a typed ID. */
public final class Picker {
    private Picker() {}

    static abstract class Preview extends EditableString {
        abstract String problem();
    }

    public static Optional<Component> error(EditableConfigGroup group) {
        for (var value : group.getValues()) {
            if (value instanceof Preview preview) {
                var problem = preview.problem();
                if (!problem.isEmpty()) return Optional.of(Component.translatable(problem));
            }
        }
        for (var child : group.getSubgroups()) {
            var error = error(child);
            if (error.isPresent()) return error;
        }
        return Optional.empty();
    }

    // Keep FTB's native text field, focus and cancel handling. Show the allowed range
    // inside this field's popup whenever the current text cannot be accepted.
    static final class NumericOverlay<T extends Number> extends EditStringConfigOverlay<T> {
        private final Component range;

        NumericOverlay(Widget clicked, EditableNumber<T> field, ConfigCallback callback) {
            super(clicked.getGui(), field, callback);
            range = Component.translatable("questweft.editor.numeric", field.min.toString(), field.max.toString());
            width = Math.max(width, getGui().getTheme().getStringWidth(range) + 8);
            var offset = clicked instanceof PosProvider p ? p.getOverlayOffset() : PosProvider.Offset.NONE;
            setPos(clicked.getX() - getGui().getX() + offset.x(), clicked.getY() - getGui().getY() + offset.y());
        }

        @Override public void alignWidgets() {
            super.alignWidgets();
            height += getGui().getTheme().getFontHeight() + 4;
        }

        boolean invalid() { return !textBox.isTextValid(); }

        @Override public void drawBackground(net.minecraft.client.gui.GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
            super.drawBackground(graphics, theme, x, y, w, h);
            theme.drawString(graphics, range, x + 3, y + 18, invalid()
                    ? dev.ftb.mods.ftblibrary.icon.Color4I.rgb(0xff7070)
                    : dev.ftb.mods.ftblibrary.icon.Color4I.WHITE, Theme.SHADOW);
        }
    }

    // FTB's integer decoder accepts empty signs as zero, treats leading zero as octal,
    // and increments before checking bounds. Keep a draft strictly decimal and unsigned.
    static EditableInt integer(int lower, int upper) {
        return new EditableInt(lower, upper) {
            @Override public void onClicked(Widget clicked, MouseButton button, ConfigCallback callback) {
                clicked.getGui().pushModalPanel(new NumericOverlay<>(clicked, this, callback));
            }

            @Override public boolean parse(Consumer<Integer> setter, String text) {
                if (text.isEmpty() || !text.chars().allMatch(c -> c >= '0' && c <= '9')) return false;
                int parsed;
                try { parsed = Integer.parseInt(text, 10); }
                catch (NumberFormatException e) { return false; }
                return parsed >= min && parsed <= max && okValue(setter, parsed);
            }

            @Override public Optional<Integer> scrollValue(Integer current, boolean forward) {
                if (forward ? current >= max : current <= min) return Optional.empty();
                return Optional.of(current + (forward ? 1 : -1));
            }
        };
    }

    static EditableLong amount(long lower, long upper) {
        return new EditableLong(lower, upper) {
            @Override public void onClicked(Widget clicked, MouseButton button, ConfigCallback callback) {
                clicked.getGui().pushModalPanel(new NumericOverlay<>(clicked, this, callback));
            }

            @Override public boolean parse(Consumer<Long> setter, String text) {
                if (text.isEmpty() || !text.chars().allMatch(c -> c >= '0' && c <= '9')) return false;
                long parsed;
                try { parsed = Long.parseLong(text, 10); }
                catch (NumberFormatException e) { return false; }
                return parsed >= min && parsed <= max && okValue(setter, parsed);
            }

            @Override public Optional<Long> scrollValue(Long current, boolean forward) {
                if (forward ? current >= max : current <= min) return Optional.empty();
                return Optional.of(current + (forward ? 1L : -1L));
            }
        };
    }

    static EditableConfigValue<ItemStack> item(EditableConfigGroup group, String id, boolean block, Consumer<String> apply) {
        Consumer<ItemStack> select = stack -> {
            if (stack == null || stack.isEmpty()) return;
            if (block) {
                if (stack.getItem() instanceof BlockItem) apply.accept(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(((BlockItem)stack.getItem()).getBlock()).toString());
            } else apply.accept(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        };
        return group.addItemStack(id, ItemStack.EMPTY, select, ItemStack.EMPTY, true, true).setNameKey("questweft.pick." + id);
    }

    static String withSide(String filter, String id) {
        int at = filter.indexOf('@');
        if (filter.indexOf('[') >= 0 && filter.indexOf('[') < at) return id;
        return at < 0 ? id : id + filter.substring(at);
    }

    static EditableConfigValue<dev.ftb.mods.ftblibrary.platform.fluid.FluidStack> fluid(EditableConfigGroup group, Consumer<String> apply) {
        return group.addFluidStack("choose_fluid", dev.ftb.mods.ftblibrary.platform.fluid.FluidStack.empty(), stack -> {
            if (stack != null && !stack.isEmpty()) apply.accept(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(stack.fluid()).toString());
        }, dev.ftb.mods.ftblibrary.platform.fluid.FluidStack.empty(), true).setNameKey("questweft.pick.choose_fluid");
    }

    static dev.ftb.mods.ftblibrary.util.NameMap<String> choices(java.util.Map<String, Component> labels) {
        var keys = new java.util.ArrayList<>(labels.keySet());
        keys.sort(java.util.Comparator.comparing((String id) -> labels.get(id).getString()).thenComparing(id -> id));
        keys.addFirst("");
        return dev.ftb.mods.ftblibrary.util.NameMap.of("", keys).id(key -> key.isEmpty() ? "none" : "id_" + key)
                .name(key -> key.isEmpty() ? Component.translatable("questweft.editor.manual")
                        : labels.get(key).copy().append(" [" + key + "]")).create();
    }

    static String elapsed(long ticks, int duration) {
        return duration % 20 == 0 ? clock(ticks) : Math.max(0L, ticks) + "t";
    }

    static String clock(long ticks) {
        long seconds = Math.max(0L, ticks) / 20;
        return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
