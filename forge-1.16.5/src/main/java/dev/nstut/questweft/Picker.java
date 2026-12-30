package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.*;
import dev.ftb.mods.ftblibrary.config.ui.EditConfigFromStringScreen;
import dev.ftb.mods.ftblibrary.ui.*;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.BlockItem;
import java.util.function.Consumer;

/** Native selection action. An untouched empty picker never clears a typed ID. */
final class Picker {
    static abstract class Preview extends StringConfig {
        abstract String problem();
    }

    // Retain FTB's input, focus and cancel behavior and add a localized range below its field.
    static final class NumericScreen<T extends Number> extends EditConfigFromStringScreen<T> {
        private final ITextComponent range;
        private TextBox input;

        NumericScreen(NumberConfig<T> field, ConfigCallback callback) {
            super(field, callback);
            range = new TranslationTextComponent("questweft.editor.numeric", field.min.toString(), field.max.toString());
            setSize(Math.max(width, getTheme().getStringWidth(range) + 16), 68);
        }

        @Override public void alignWidgets() {
            super.alignWidgets();
            for (Widget widget : widgets) {
                if (widget instanceof Button) {
                    int size = width / 2 - 10;
                    widget.setPosAndSize(widget.posX == 8 ? 8 : width - size - 8, height - 24, size, 16);
                } else if (widget instanceof TextBox) {
                    input = (TextBox) widget;
                    input.setWidth(width - 16);
                }
            }
        }

        boolean invalid() { return input != null && !input.isTextValid(); }

        @Override public void drawBackground(com.mojang.blaze3d.matrix.MatrixStack stack, Theme theme,
                                              int x, int y, int w, int h) {
            super.drawBackground(stack, theme, x, y, w, h);
            theme.drawString(stack, range, x + 8, y + 29, invalid() ? Color4I.rgb(0xff7070) : Color4I.WHITE, Theme.SHADOW);
        }
    }

    // Legacy FTB uses Long.decode and narrows to int. Reject overflow and parse leading zeros in base ten.
    static IntConfig integer(int lower, int upper) {
        return new IntConfig(lower, upper) {
            @Override public void onClicked(MouseButton button, ConfigCallback callback) {
                new NumericScreen<>(this, callback).openGui();
            }

            @Override public boolean parse(Consumer<Integer> setter, String text) {
                if (!text.matches("[0-9]+")) return false;
                int parsed;
                try { parsed = Integer.parseInt(text); }
                catch (NumberFormatException overflow) { return false; }
                if (parsed < lower || parsed > upper) return false;
                if (setter != null) setter.accept(parsed);
                return true;
            }
        };
    }

    static LongConfig amount(long lower, long upper) {
        return new LongConfig(lower, upper) {
            @Override public void onClicked(MouseButton button, ConfigCallback callback) {
                new NumericScreen<>(this, callback).openGui();
            }

            @Override public boolean parse(Consumer<Long> setter, String text) {
                if (!text.matches("[0-9]+")) return false;
                long parsed;
                try { parsed = Long.parseLong(text); }
                catch (NumberFormatException overflow) { return false; }
                if (parsed < lower || parsed > upper) return false;
                if (setter != null) setter.accept(parsed);
                return true;
            }
        };
    }

    static dev.ftb.mods.ftblibrary.config.ItemStackConfig item(dev.ftb.mods.ftblibrary.config.ConfigGroup group, String id, boolean block, Consumer<String> apply) {
        Consumer<ItemStack> select = stack -> {
            if (stack == null || stack.isEmpty()) return;
            if (block) {
                if (stack.getItem() instanceof BlockItem) apply.accept(net.minecraft.util.registry.Registry.BLOCK.getKey(((BlockItem)stack.getItem()).getBlock()).toString());
            } else apply.accept(net.minecraft.util.registry.Registry.ITEM.getKey(stack.getItem()).toString());
        };
        dev.ftb.mods.ftblibrary.config.ItemStackConfig choice =
                group.addItemStack(id, ItemStack.EMPTY, select, ItemStack.EMPTY, true, true);
        choice.setNameKey("questweft.pick." + id);
        return choice;
    }

    static String withSide(String filter, String id) {
        int at = filter.indexOf('@');
        return at < 0 ? id : id + filter.substring(at);
    }

    static String clock(long ticks, long goal) {
        if (goal % 20 == 0) return clock(ticks);
        long hundredths = Math.max(0L, ticks) % 20 * 5;
        return clock(ticks) + (hundredths < 10 ? ".0" : ".") + hundredths;
    }

    static String clock(long ticks) {
        long seconds = Math.max(0L, ticks) / 20;
        return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
