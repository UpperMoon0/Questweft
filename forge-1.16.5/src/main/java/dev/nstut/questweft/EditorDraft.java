package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.*;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.nstut.questweft.api.EditorRules;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.TranslationTextComponent;

import static dev.nstut.questweft.Condition.Comparison;

/** Preview, validation and save must all use the same unsaved values. */
public final class EditorDraft extends Picker.Preview {
    private final Selection.Draft scope;
    private final ResourceLocation key;
    private final MeasurementTask task;
    private final EditorRules.Rule rule;
    private final StringConfig filter;
    private final ItemStackConfig picked;
    private final FluidConfig fluid;
    final LongConfig amount;
    final IntConfig ticks;
    final EnumConfig<Comparison> mode;

    EditorDraft(MeasurementTask task, ConfigGroup group, Selection.Draft scope, ResourceLocation key, String target,
                long threshold, int duration, Comparison comparison) {
        this.task = task;
        this.scope = scope;
        this.key = key;
        rule = EditorRules.forMetric(key);
        filter = group.add("filter", new StringConfig() {
            @Override public void onClicked(dev.ftb.mods.ftblibrary.ui.input.MouseButton button, ConfigCallback callback) {
                if (rule.kind() == EditorRules.Kind.BLOCK) new IdSuggestions(this, callback, "blocks", rule).openGui();
                else if (key.toString().equals("questweft_mekanism:chemical_stock"))
                    new IdSuggestions(this, callback, "chemicals", rule).openGui();
                else super.onClicked(button, callback);
            }

            @Override public void addInfo(TooltipList list) {
                super.addInfo(list);
                String error = problem();
                if (!error.isEmpty()) list.add(new TranslationTextComponent(error).withStyle(TextFormatting.RED));
            }
        }, target, ignored -> {}, "");
        String label = task.presentation.filterLabel();
        if (!label.isEmpty()) filter.setNameKey(label);
        boolean block = rule.kind() == EditorRules.Kind.BLOCK;
        String picker = block ? "choose_block" : "choose_item";
        picked = block || rule.kind() == EditorRules.Kind.ITEM
                ? group.addItemStack(picker, ItemStack.EMPTY, ignored -> {}, ItemStack.EMPTY, true, true) : null;
        if (picked != null) picked.setNameKey("questweft.pick." + picker);
        fluid = rule.kind() == EditorRules.Kind.FLUID
                ? group.add("choose_fluid", new FluidConfig(true), Fluids.EMPTY, ignored -> {}, Fluids.EMPTY) : null;
        if (fluid != null) fluid.setNameKey("questweft.pick.choose_fluid");
        amount = group.add("threshold", Picker.amount(0, Long.MAX_VALUE), threshold, ignored -> {}, 1L);
        ticks = group.add("duration", Picker.integer(0, Integer.MAX_VALUE), duration, ignored -> {}, 0);
        ticks.setNameKey("questweft.editor.ticks");
        mode = group.addEnum("comparison", comparison, ignored -> {},
                NameMap.of(Comparison.MINIMUM, comparison == Comparison.INVALID ? Comparison.values()
                                : new Comparison[]{Comparison.MINIMUM, Comparison.MAXIMUM, Comparison.EXACT})
                        .name(v -> new TranslationTextComponent("questweft." + v.name())).create());
        // Preserve task-specific names supplied by integrations and language packs.
        String prefix = "ftbquests.task." + key.getNamespace() + "." + key.getPath() + ".";
        net.minecraft.util.text.LanguageMap language = net.minecraft.util.text.LanguageMap.getInstance();
        if (label.isEmpty() && !language.has(prefix + "filter")) {
            filter.setNameKey(block
                    ? "questweft.editor.block_filter" : "questweft.editor.resource_filter");
        }
        if (!language.has(prefix + "threshold")) amount.setNameKey("questweft.editor.target");
        if (!language.has(prefix + "comparison")) mode.setNameKey("questweft.editor.comparison");
    }

    String resource() {
        String current = filter.value;
        if (picked != null && !picked.value.isEmpty()) {
            if (rule.kind() == EditorRules.Kind.BLOCK) {
                if (!(picked.value.getItem() instanceof BlockItem)) return "minecraft:air";
                return Picker.withSide(current, Registry.BLOCK.getKey(((BlockItem) picked.value.getItem()).getBlock()).toString());
            }
            String item = Registry.ITEM.getKey(picked.value.getItem()).toString();
            if (rule.medium()) return picked.value.hasTag() ? item + picked.value.getTag() : item;
            return Picker.withSide(current, item);
        }
        if (fluid != null && fluid.value != Fluids.EMPTY)
            return Picker.withSide(current, Registry.FLUID.getKey(fluid.value).toString());
        return current;
    }

    String problem() {
        if (ticks.value < 0) return "questweft.editor.ticks.tooltip";
        if (amount.value < 0) return "questweft.editor.threshold";
        String issue = scope.problem();
        if (!issue.isEmpty()) return issue;
        if (mode.value == Comparison.INVALID) return "questweft.editor.bad_comparison";
        if (amount.value > 1 && !scope.sumsMany() && EditorRules.isFlag(key)) return "questweft.editor.flag";
        if (!rule.medium() && scope.inventory() && resource().contains("@")) return "questweft.editor.inventory_side";
        String target = resource();
        String error = rule.problem(target);
        return error.isEmpty() ? task.presentation.problem(target) : error;
    }

    ITextComponent fullPreview() {
        String error = problem();
        if (!error.isEmpty()) return new TranslationTextComponent(error).withStyle(TextFormatting.RED);
        return task.terms(mode.value, amount.value, resource(), ticks.value);
    }

    @Override public ITextComponent getStringForGUI(String ignored) {
        ITextComponent full = fullPreview();
        // FTB 1605 truncates entry values to 150 pixels, even on a wide display.
        if (net.minecraft.client.Minecraft.getInstance().font.width(full) <= 150 || !problem().isEmpty()) return full;
        return task.terms(mode.value, amount.value, "", ticks.value);
    }

    @Override public void addInfo(TooltipList list) {
        list.add(new TranslationTextComponent("questweft.goal", task.getType().getDisplayName(), fullPreview()));
    }

    public static boolean invalid(ConfigGroup group) {
        for (ConfigValue<?> entry : group.getValues()) {
            if (entry instanceof Picker.Preview && !((Picker.Preview) entry).problem().isEmpty()) return true;
        }
        for (ConfigGroup child : group.getGroups()) if (invalid(child)) return true;
        return false;
    }
}
