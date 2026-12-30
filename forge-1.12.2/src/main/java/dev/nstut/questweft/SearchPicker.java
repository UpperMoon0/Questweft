package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.*;
import com.feed_the_beast.ftblib.lib.gui.*;
import com.feed_the_beast.ftblib.lib.gui.misc.GuiButtonListBase;
import com.feed_the_beast.ftblib.lib.gui.misc.GuiSelectFluid;
import com.feed_the_beast.ftblib.lib.icon.Icon;
import com.feed_the_beast.ftblib.lib.util.misc.MouseButton;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/** Client-only actions. Config replay never mutates an objective through the search button. */
final class SearchPicker {
    private interface Open { void show(IOpenableGui parent, Runnable changed); }

    private static void action(ConfigGroup group, String id, Open open) {
        group.add(id, new ConfigString("") {
            @Override public void onClicked(IOpenableGui gui, ConfigValueInstance field, MouseButton button, Runnable changed) {
                if (field.getCanEdit()) open.show(gui, changed);
            }
            @Override public net.minecraft.util.text.ITextComponent getStringForGUI() {
                return new TextComponentTranslation("questweft.search");
            }
        }, null).setDisplayName(new TextComponentTranslation("questweft." + id));
    }

    static void fluid(ConfigGroup group, Supplier<String> current, Consumer<String> apply, boolean sided) {
        action(group, "choose_fluid", (parent, changed) -> {
            GuiSelectFluid list = new GuiSelectFluid(parent, () -> null, fluid -> {
                String value = fluid == null ? "" : fluid.getName();
                apply.accept(sided ? Picker.withSide(current.get(), value) : value);
                changed.run();
            });
            list.focus();
            list.openGui();
        });
    }

    static Map<String, String> recipes() {
        Map<String, String> items = new TreeMap<>();
        for (IRecipe recipe : ForgeRegistries.RECIPES) {
            if (recipe.getRegistryName() == null || recipe.getRecipeOutput().isEmpty()) continue;
            items.put(recipe.getRegistryName().toString(), recipe.getRecipeOutput().getDisplayName());
        }
        return items;
    }

    static void add(ConfigGroup group, String id, Supplier<Map<String, String>> choices, Consumer<String> apply) {
        action(group, id, (parent, changed) -> show(parent, changed, new TreeMap<>(choices.get()), apply));
    }

    private static void show(IOpenableGui editor, Runnable changed, Map<String, String> rows, Consumer<String> apply) {
        GuiButtonListBase list = new GuiButtonListBase() {
            @Override public void addButtons(Panel panel) {
                for (Map.Entry<String, String> entry : rows.entrySet()) {
                    SimpleTextButton row = new SimpleTextButton(panel, entry.getValue() + " [" + entry.getKey() + "]", Icon.EMPTY) {
                        @Override public void onClicked(MouseButton button) {
                            apply.accept(entry.getKey());
                            editor.openGui();
                            changed.run();
                        }
                    };
                    row.setWidth(Math.min(row.width, 245));
                    panel.add(row);
                }
            }
        };
        list.setHasSearchBox(true);
        list.focus();
        list.openGui();
    }
}
