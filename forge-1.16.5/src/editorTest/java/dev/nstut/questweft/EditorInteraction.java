package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.*;
import dev.ftb.mods.ftblibrary.config.ui.EditConfigFromStringScreen;
import dev.ftb.mods.ftblibrary.config.ui.EditConfigScreen;
import dev.ftb.mods.ftblibrary.config.ui.SelectItemStackScreen;
import dev.ftb.mods.ftblibrary.ui.*;
import dev.ftb.mods.ftblibrary.ui.input.Key;
import dev.ftb.mods.ftblibrary.ui.input.KeyModifiers;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.api.EditorRules;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Exercise FTB's creation callback locally, before the quest tree would send its edit packet. */
final class EditorInteraction {
    private static final Key ENTER = new Key(GLFW.GLFW_KEY_ENTER, 0, 0);

    static void run(Chapter chapter) throws Exception {
        if (!EditorRules.forMetric(new ResourceLocation("example:custom")).problem("a@b@c").isEmpty()
                || !EditorRules.forMetric(new ResourceLocation("questweft:items")).problem("bread@north").isEmpty())
            throw new AssertionError("Shorthand or third-party syntax");
        checkAdvice(new Quest(chapter));
        checkRates(new Quest(chapter));
        checkFlags("questweft:infrastructure", "questweft:items");
        check(chapter, "questweft:items", "minecraft:bread@invalid", "choose_item", "minecraft:bread");
        check(chapter, "questweft:infrastructure", "minecraft:stone", "choose_block", "minecraft:barrel");
        if ("1".equals(System.getenv("QUESTWEFT_EDITOR_PACK"))) {
            EditorRules.Rule cells = EditorRules.forMetric(new ResourceLocation("questweft_ae2:cells"));
            if (cells.problem("minecraft:bread").isEmpty() || !cells.problem("").isEmpty()
                    || !cells.problem("appliedenergistics2:1k_storage_cell").isEmpty())
                throw new AssertionError("AE2 cell membership");
            for (String metric : new String[]{"qio_capacity", "boiler_formed", "sps_production"}) {
                EditorRules.Rule rule = EditorRules.forMetric(new ResourceLocation("questweft_mekanism:" + metric));
                if (rule.problem("minecraft:bread").isEmpty() || !rule.problem("").isEmpty())
                    throw new AssertionError("Unexpected filter accepted for " + metric);
            }
            System.out.println("QUESTWEFT_PROVIDER_FILTERS_OK");
            checkFlags("questweft_ae2:online", "questweft_ae2:item_stock");
            checkFlags("questweft_refined_storage:online", "questweft_refined_storage:disk_percent");
            checkFlags("questweft_refined_storage:controller", "questweft_refined_storage:disk_percent");
            checkFlags("questweft_create:turning", "questweft_create:rpm");
            checkFlags("questweft_mekanism:machine_active", "questweft_mekanism:qio_stock");
            check(chapter, "questweft_refined_storage:online", "minecraft:bread", "", "");
            check(chapter, "questweft_refined_storage:controller", "minecraft:bread", "", "");
            check(chapter, "questweft_ae2:online", "minecraft:bread", "", "");
            check(chapter, "questweft_refined_storage:disk_percent", "minecraft:bread", "choose_item", "refinedstorage:1k_storage_disk");
            check(chapter, "questweft_create:rpm", "create:millstone@north", "choose_block", "create:millstone");
            check(chapter, "questweft_mekanism:machine_active", "mekanism:basic_smelting_factory@north", "choose_block", "mekanism:basic_smelting_factory");
        }
    }

    private static void checkFlags(String flag, String quantity) {
        ResourceLocation yes = new ResourceLocation(flag), no = new ResourceLocation(quantity);
        if (TaskTypes.TYPES.get(yes) == null || TaskTypes.TYPES.get(no) == null
                || !EditorRules.isFlag(yes) || EditorRules.isFlag(no))
            throw new AssertionError("Metric registration " + flag + " / " + quantity);
        System.out.println("QUESTWEFT_FLAG_REGISTRATION_OK " + flag + " true " + quantity + " false");
    }

    private static void expect(ConfigGroup group, String key) {
        String error = group.getValues().stream().filter(Picker.Preview.class::isInstance)
                .map(Picker.Preview.class::cast).findFirst().orElseThrow(AssertionError::new).problem();
        String expected = key.isEmpty() ? "" : "questweft.editor." + key;
        if (!error.equals(expected) || EditorDraft.invalid(group) != !expected.isEmpty())
            throw new AssertionError("Expected " + expected + ", got " + error);
    }

    private static void checkRates(Quest quest) {
        Task task = TaskType.createTask(quest, "questweft:item_production");
        ConfigGroup fields = task.createSubGroup(new ConfigGroup("ftbquests"));
        task.getConfig(fields);
        ((BooleanConfig) value(fields, "best")).setCurrentValue(true);
        expect(fields, "invalid_interval");
        ((IntConfig) value(fields, "window")).setCurrentValue(20);
        expect(fields, "");
        ((IntConfig) value(fields, "sustain")).setCurrentValue(100);
        expect(fields, "invalid_interval");
        ((IntConfig) value(fields, "sustain")).setCurrentValue(0);
        ((BooleanConfig) value(fields, "consecutive")).setCurrentValue(true);
        expect(fields, "invalid_interval");
        ((BooleanConfig) value(fields, "best")).setCurrentValue(false);
        ((IntConfig) value(fields, "batches")).setCurrentValue(2);
        ((LongConfig) value(fields, "count")).setCurrentValue(Long.MAX_VALUE);
        expect(fields, "bad_total");
        ((LongConfig) value(fields, "count")).setCurrentValue(Long.MAX_VALUE / 2);
        expect(fields, "");
        System.out.println("Questweft editor blocked incompatible best modes and overflowing batch total");
    }

    @SuppressWarnings("unchecked")
    private static void checkScope(ConfigGroup fields, StringConfig filter, boolean flag) {
        ConfigValue<Selection.Scope> scope = (ConfigValue<Selection.Scope>) value(fields, "scope");
        ConfigValue<Selection.Aggregate> aggregation = (ConfigValue<Selection.Aggregate>) value(fields, "aggregation");
        StringConfig dim = (StringConfig) value(fields, "dimension");
        StringConfig corners = (StringConfig) value(fields, "corners");
        if (flag) {
            expect(fields, "flag");
            scope.setCurrentValue(Selection.Scope.LINKED);
            expect(fields, "");
            aggregation.setCurrentValue(Selection.Aggregate.HIGHEST);
            expect(fields, "flag");
            aggregation.setCurrentValue(Selection.Aggregate.SUM);
        } else {
            filter.setCurrentValue("bread@north");
            for (Selection.Scope selected : java.util.Arrays.asList(Selection.Scope.PLAYER, Selection.Scope.TEAM)) {
                scope.setCurrentValue(selected);
                expect(fields, "inventory_side");
            }
            filter.setCurrentValue("bread");
            expect(fields, "");
            scope.setCurrentValue(Selection.Scope.DIMENSION);
            expect(fields, "bad_dimension");
            dim.setCurrentValue("overworld");
            expect(fields, "bad_dimension");
            dim.setCurrentValue("minecraft:overworld");
            expect(fields, "");
            scope.setCurrentValue(Selection.Scope.AREA);
            expect(fields, "bad_corners");
            corners.setCurrentValue("0 1 2 3 4 2147483648");
            expect(fields, "bad_corners");
            corners.setCurrentValue("-5, 1, 2, 3, 4, 5");
            expect(fields, "");
            dim.setCurrentValue("");
            expect(fields, "bad_dimension");
            corners.setCurrentValue("");
            filter.setCurrentValue("");
            System.out.println("Questweft editor checked PLAYER/TEAM faces, DIMENSION ID and AREA coordinates");
        }
        scope.setCurrentValue(Selection.Scope.SINGLE);
    }

    private static void checkAdvice(Quest quest) throws Exception {
        MeasurementTask task = (MeasurementTask) TaskType.createTask(quest, "questweft:items");
        Observation.Reply reading = new Observation.Reply(task.id, new UUID(0, 0), Observation.Status.VALUE, 2, 0, 0, 1);
        for (String mode : new String[]{"MINIMUM", "MAXIMUM", "EXACT"}) {
            CompoundNBT tag = new CompoundNBT();
            tag.putLong("threshold", 4);
            tag.putString("comparison", mode);
            task.readData(tag);
            TooltipList tips = new TooltipList();
            task.appendReading(tips, reading);
            if (field(tips, "lines", List.class).size() != (mode.equals("MINIMUM") ? 2 : 1))
                throw new AssertionError("Unexpected advice for " + mode);
        }
        System.out.println("QUESTWEFT_LOW_ADVICE_OK");
    }

    private static void check(Chapter chapter, String metric, String invalid, String picker, String expected) throws Exception {
        TaskType type = TaskTypes.TYPES.get(new ResourceLocation(metric));
        List<Task> created = new ArrayList<>();
        type.getGuiProvider().openCreationGui(() -> {}, new Quest(chapter), created::add);
        EditConfigScreen editor = (EditConfigScreen) screen();
        ConfigGroup group = field(editor, "group", ConfigGroup.class);
        while (group.getValues().stream().noneMatch(v -> "threshold".equals(v.id)))
            group = group.getGroups().iterator().next();
        EditorDraft preview = (EditorDraft) value(group, "preview");
        edit(editor, preview.amount, "33 RPM", "033");
        edit(editor, preview.ticks, "-", "1200");
        StringConfig target = (StringConfig) value(group, "filter");
        Button save = field(editor, "buttonAccept", Button.class);
        boolean flag = EditorRules.isFlag(new ResourceLocation(metric));
        if (flag || metric.equals("questweft:items")) checkScope(group, target, flag);
        if (flag) {
            save.onClicked(MouseButton.LEFT);
            if (!created.isEmpty()) throw new AssertionError("Accepted single-source flag " + metric);
            edit(editor, preview.amount, "9223372036854775808", "1");
            System.out.println("QUESTWEFT_FLAG_THRESHOLD_OK " + metric + " rejected 33 single, accepted 33 linked sum");
        }
        long threshold = flag ? 1L : 33L;
        edit(editor, target, null, invalid);
        if (metric.equals("questweft:items")) {
            edit(editor, target, null, "absent_provider:bread");
            save.onClicked(MouseButton.LEFT);
            if (!created.isEmpty() || !"questweft.editor.missing_resource".equals(preview.problem())
                    || preview.amount.value != threshold || preview.ticks.value != 1200)
                throw new AssertionError("Unavailable target provider");
            System.out.println("QUESTWEFT_MISSING_RESOURCE_PROVIDER_OK");
            edit(editor, target, null, invalid);
        }
        save.onClicked(MouseButton.LEFT);
        if (!created.isEmpty() || preview.amount.value != threshold || preview.ticks.value != 1200 || preview.problem().isEmpty())
            throw new AssertionError("Invalid draft " + metric);
        edit(editor, target, null, "");
        if (!picker.isEmpty()) {
            value(group, picker).onClicked(MouseButton.LEFT, changed -> editor.openGui());
            SelectItemStackScreen select = (SelectItemStackScreen) screen();
            String name = new ItemStack(Registry.ITEM.get(new ResourceLocation(expected))).getHoverName().getString();
            TextBox search = field(select, "searchBox", TextBox.class);
            for (char c : name.toCharArray()) search.charTyped(c, KeyModifiers.NONE);
            if (!search.getText().equals(name)) throw new AssertionError("Search field " + name);
            // Resolve the native search synchronously instead of waiting for the refresh timer.
            List<Widget> results = select.getItems(search.getText().toLowerCase(Locale.ROOT), field(select, "panelStacks", Panel.class));
            Button hit = (Button) results.stream().filter(w -> w.getTitle().getString().equals(name)).findFirst()
                    .orElseThrow(() -> new AssertionError("No result for " + name));
            hit.onClicked(MouseButton.LEFT);
            field(select, "buttonAccept", Button.class).onClicked(MouseButton.LEFT);
        }
        String terms = preview.fullPreview().getString();
        save.onClicked(MouseButton.LEFT);
        if (created.size() != 1) throw new AssertionError("Callback " + metric + " " + terms);
        CompoundNBT data = new CompoundNBT();
        created.get(0).writeData(data);
        Task copy = TaskType.createTask(new Quest(chapter), metric);
        copy.readData(data);
        if (!expected.equals(data.getString("filter")) || data.getLong("threshold") != threshold || data.getInt("duration") != 1200
                || !((MeasurementTask) copy).fullObjective().getString().endsWith(terms))
            throw new AssertionError(metric + " " + terms + " " + data);
        if (!"1:00".equals(copy.formatMaxProgress()) || !"0:30".equals(copy.formatProgress(null, 600)))
            throw new AssertionError("Mixed clock and tick units");
        if (metric.endsWith(":online") && !((MeasurementTask) copy).terms(
                Condition.Comparison.MINIMUM, 1, "", 1200).getString().equals(">= 1 network for 1200 ticks"))
            throw new AssertionError("Single network units");
        System.out.println("QUESTWEFT_NATIVE_EDITOR_OK " + metric + " " + terms);
    }

    private static void edit(EditConfigScreen editor, ConfigValue<?> value, String invalid, String valid) throws Exception {
        value.onClicked(MouseButton.LEFT, changed -> editor.openGui());
        EditConfigFromStringScreen<?> overlay = (EditConfigFromStringScreen<?>) screen();
        TextBox box = textBox(overlay);
        if (invalid != null) {
            box.setText(invalid);
            box.keyPressed(ENTER);
            if (box.isTextValid() || screen() != overlay) throw new AssertionError("Accepted " + invalid);
        }
        box.setText(valid);
        box.keyPressed(ENTER);
        if (screen() != editor) throw new AssertionError("Failed to enter " + valid);
    }

    private static TextBox textBox(EditConfigFromStringScreen<?> screen) {
        return screen.widgets.stream().filter(TextBox.class::isInstance).map(TextBox.class::cast)
                .findFirst().orElseThrow(AssertionError::new);
    }

    static void showInvalidNumber() throws Exception {
        EditConfigScreen editor = (EditConfigScreen) screen();
        ConfigGroup group = field(editor, "group", ConfigGroup.class);
        while (group.getValues().stream().noneMatch(v -> "threshold".equals(v.id)))
            group = group.getGroups().iterator().next();
        value(group, "threshold").onClicked(MouseButton.LEFT, changed -> {});
        Picker.NumericScreen<?> overlay = (Picker.NumericScreen<?>) screen();
        textBox(overlay).setText("33 RPM");
        if (!overlay.invalid()) throw new AssertionError("Numeric popup accepted units");
    }

    private static BaseScreen screen() {
        return ((ScreenWrapper) Minecraft.getInstance().screen).getGui();
    }

    private static ConfigValue<?> value(ConfigGroup group, String key) {
        return group.getValues().stream().filter(v -> key.equals(v.id)).findFirst().orElseThrow(AssertionError::new);
    }

    // The 1605 screens do not expose their fields or action buttons.
    private static <T> T field(Object object, String name, Class<T> type) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(object));
    }
}
