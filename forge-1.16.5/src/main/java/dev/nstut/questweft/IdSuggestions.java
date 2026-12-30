package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.ConfigCallback;
import dev.ftb.mods.ftblibrary.config.StringConfig;
import dev.ftb.mods.ftblibrary.config.ui.EditConfigFromStringScreen;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.ui.*;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.nstut.questweft.api.EditorRules;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.StringTextComponent;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryManager;
import java.util.*;

/** Keep native text entry for IDs supplied only on the server. Suggestions live for one dialog. */
final class IdSuggestions extends EditConfigFromStringScreen<String> {
    private final SortedSet<String> choices = new TreeSet<>();
    private final List<Row> rows = new ArrayList<>();
    private TextBox input;
    private String last;
    private final ConfigCallback result;

    static StringConfig field(String mode) {
        return new StringConfig() {
            @Override public void onClicked(MouseButton button, ConfigCallback callback) {
                new IdSuggestions(this, callback, mode, null).openGui();
            }
        };
    }

    IdSuggestions(StringConfig config, ConfigCallback callback, String mode, EditorRules.Rule rule) {
        super(config, callback);
        result = callback;
        setSize(298, 148);
        if (mode.equals("recipes")) {
            net.minecraft.client.world.ClientWorld level = net.minecraft.client.Minecraft.getInstance().level;
            if (level != null) level.getRecipeManager().getRecipes().forEach(r -> choices.add(r.getId().toString()));
        } else if (!EvidenceTypes.fixedChemical(mode).isEmpty()) {
            choices.add(EvidenceTypes.fixedChemical(mode));
        } else if (mode.equals("chemicals") || EvidenceTypes.chemical(mode)) {
            Map<String, List<String>> types = new TreeMap<>();
            for (String type : new String[]{"gas", "infuse_type", "pigment", "slurry"}) {
                net.minecraftforge.registries.IForgeRegistry<?> registry =
                        RegistryManager.ACTIVE.getRegistry(new ResourceLocation("mekanism", type));
                if (registry == null) continue;
                for (ResourceLocation id : registry.getKeys()) if (!id.getPath().equals("empty"))
                    types.computeIfAbsent(id.toString(), ignored -> new ArrayList<>())
                            .add(type.equals("infuse_type") ? "infusion" : type);
            }
            types.forEach((id,kinds) -> {
                if (kinds.size() == 1) choices.add(id);
                else if (rule == null) kinds.forEach(kind -> choices.add(kind + "/" + id));
            });
        } else {
            for (ResourceLocation id : ForgeRegistries.BLOCKS.getKeys())
                if (rule.problem(id.toString()).isEmpty()) choices.add(id.toString());
        }
    }

    @Override public boolean onClosedByKey(dev.ftb.mods.ftblibrary.ui.input.Key key) {
        // FTB Library 1605.3.5 saves its current draft on Escape. For these
        // dialogs, match the native Cancel button and leave the field alone.
        if (key.esc()) {
            result.save(false);
            return false;
        }
        return super.onClosedByKey(key);
    }

    @Override public void addWidgets() {
        super.addWidgets();
        for (Widget widget : widgets) {
            if (widget instanceof TextBox) {
                input = (TextBox)widget;
                input.setWidth(width - 16);
            } else if (widget instanceof Button) {
                int size = width / 2 - 10;
                widget.setPosAndSize(widget.posX == 8 ? 8 : width - size - 8, height - 24, size, 16);
            }
        }
        rows.clear();
        for (int i = 0; i < 5; i++) {
            Row row = new Row();
            row.setPosAndSize(8, 28 + i * 18, width - 16, 16);
            rows.add(row);
            add(row);
        }
        last = null;
        update();
    }

    void update() {
        if (input == null || input.getText().equals(last)) return;
        last = input.getText();
        String query = last.trim().toLowerCase(Locale.ROOT);
        int i = 0;
        if (choices.contains(query)) rows.get(i++).display(query);
        for (String choice : choices) {
            if (i == rows.size()) break;
            if (!choice.equals(query) && choice.contains(query)) rows.get(i++).display(choice);
        }
        while (i < rows.size()) rows.get(i++).display("");
    }

    @Override public void drawBackground(com.mojang.blaze3d.matrix.MatrixStack stack, Theme theme,
                                          int x, int y, int w, int h) {
        update();
        super.drawBackground(stack, theme, x, y, w, h);
    }

    final class Row extends SimpleTextButton {
        String id = "";
        Row() { super(IdSuggestions.this, new StringTextComponent(""), Icon.EMPTY); }
        void display(String value) {
            id = value;
            String label = value;
            while (!label.isEmpty() && getTheme().getStringWidth(new StringTextComponent(label)) > IdSuggestions.this.width - 48)
                label = label.substring(0, label.length() - 1);
            setTitle(new StringTextComponent(label.equals(value) ? label : label + "..."));
            setWidth(IdSuggestions.this.width - 16);
        }
        @Override public boolean isEnabled() { return id != null && !id.isEmpty(); }
        @Override public boolean shouldDraw() { return isEnabled() && super.shouldDraw(); }
        @Override public void addMouseOverText(TooltipList list) { list.add(new StringTextComponent(id)); }
        @Override public void onClicked(MouseButton button) {
            if (!id.isEmpty()) {
                input.setText(id);
                input.setFocused(true);
            }
        }
    }
}
