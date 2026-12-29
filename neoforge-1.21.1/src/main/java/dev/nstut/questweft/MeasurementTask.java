package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.config.NameMap;
import dev.ftb.mods.ftblibrary.config.ConfigValue;
import dev.ftb.mods.ftblibrary.config.StringConfig;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.*;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import static dev.nstut.questweft.Condition.Comparison;

public final class MeasurementTask extends Task {
    final Selection selection = new Selection();
    private final ResourceLocation key;
    private final Metrics.Probe probe;
    private long threshold = 1;
    private int duration;
    int grace;
    private Comparison comparison = Comparison.MINIMUM;
    private String filter = "";

    public MeasurementTask(long id, Quest quest, ResourceLocation key, Metrics.Probe probe) {
        super(id, quest);
        this.key = key;
        this.probe = probe;
    }

    @Override public TaskType getType() { return TaskTypes.TYPES.get(key); }
    @Override public int autoSubmitOnPlayerTick() { return duration > 0 ? 1 : 20; }
    private Condition condition() { return new Condition(threshold, comparison, duration); }
    @Override public long getMaxProgress() { return condition().maximum(); }

    @Override
    public void submitTask(TeamData data, ServerPlayer player, ItemStack stack) {
        if (!active(data)) return;
        measure(data, player.serverLevel().getServer());
    }

    void measure(TeamData data, net.minecraft.server.MinecraftServer server) {
        Bindings.of(server).sample(data, this, key, probe, filter, condition());
    }

    boolean active(TeamData data) {
        return !data.isLocked() && !data.isCompleted(this) && data.canStartTasks(getQuest()) && checkTaskSequence(data);
    }

    boolean observable(TeamData data) {
        return !selection.inventory() && active(data) && getQuest().isSearchable(data);
    }

    private Observation.Reply latest;
    private long received, requested;

    void receive(Observation.Reply reply) {
        latest = reply;
        received = System.nanoTime();
    }

    @Override public void addMouseOverText(TooltipList list, TeamData data) {
        if (data == null || data.isCompleted(this)) return;
        if (!active(data)) {
            latest = null;
            list.add(Component.translatable(data.isLocked() ? "questweft.observe.denied" : "questweft.observe.blocked"));
            return;
        }
        if (duration > 0) list.add(Component.translatable("questweft.observe.remaining",
                Math.max(0L, duration - data.getProgress(this)), duration, grace));
        if (selection.inventory() || !getQuest().isSearchable(data)) return;
        long now = System.nanoTime();
        if (requested == 0 || now - requested >= 1_000_000_000L) {
            requested = now;
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new Observation.Ask(id));
        }
        if (latest == null || !latest.team().equals(data.getTeamId()) || now - received > 2_500_000_000L) {
            list.add(Component.translatable("questweft.observe.waiting"));
        } else if (latest.status() == Observation.Status.VALUE) {
            list.add(Component.translatable("questweft.observe.value", quantity(latest.value()), quantity(threshold)));
            if (comparison == Comparison.MINIMUM && latest.value() < threshold) {
                var tip = Component.translatableWithFallback(label("low"), "");
                if (!tip.getString().isBlank()) list.add(tip);
            }
        } else {
            list.add(Component.translatable("questweft.observe." + latest.status().name().toLowerCase(java.util.Locale.ROOT)));
        }
    }

    @Override public String formatProgress(TeamData team, long progress) {
        return duration > 0 ? Picker.clock(progress) : super.formatProgress(team, progress);
    }

    @Override public Component getAltTitle() {
        return objective(comparison, threshold, filter, duration);
    }

    private Component objective(Comparison comparison, long threshold, String filter, int duration) {
        return Component.translatable("questweft.goal", getType().getDisplayName(),
                terms(comparison, threshold, filter, duration));
    }

    private Component terms(Comparison comparison, long threshold, String filter, int duration) {
        return Component.translatable("questweft.terms",
                switch (comparison) { case MINIMUM -> "≥"; case MAXIMUM -> "≤"; case EXACT -> "="; case INVALID -> "⚠"; },
                quantity(threshold), filter.startsWith("minecraft:") ? filter.substring(10) : filter,
                duration == 0 ? Component.translatable("questweft.once") : Component.translatable("questweft.duration", duration));
    }

    private String label(String suffix) {
        return "questweft.metric." + key.getNamespace() + "." + key.getPath() + "." + suffix;
    }

    private Component quantity(long amount) {
        return Component.literal(Long.toString(amount)).append(Component.translatableWithFallback(label("unit"), ""));
    }

    private boolean itemFilter() {
        return switch (key.toString()) {
            case "questweft:items", "questweft_mekanism:qio_stock", "questweft_ae2:item_stock",
                    "questweft_refined_storage:item_stock", "questweft_refined_storage:patterns",
                    "questweft_refined_storage:jobs", "questweft_refined_storage:disks",
                    "questweft_refined_storage:disk_capacity", "questweft_refined_storage:disk_used",
                    "questweft_refined_storage:disk_percent" -> true;
            default -> false;
        };
    }

    @Override public void fillConfigGroup(ConfigGroup group) {
        super.fillConfigGroup(group);
        selection.edit(group, key.toString().equals("questweft:items"), true);
        var target = group.addString("filter", filter, v -> filter = v, "", null);
        ConfigValue<ItemStack> picked = itemFilter() ? Picker.item(group, "choose_item", false,
                id -> filter = Picker.withSide(filter, id)) : null;
        var block = key.toString().equals("questweft:infrastructure")
                ? Picker.item(group, "choose_block", true, id -> filter = id) : null;
        var fluid = key.toString().equals("questweft:fluid")
                ? Picker.fluid(group, id -> filter = Picker.withSide(filter, id)) : null;
        var amount = group.addLong("threshold", threshold, v -> threshold = v, 1, 0, Long.MAX_VALUE);
        var ticks = group.add("duration", new dev.ftb.mods.ftblibrary.config.IntConfig(0, Integer.MAX_VALUE) {
            @Override public boolean parse(java.util.function.Consumer<Integer> setter, String text) {
                // FTB treats a lone minus or an empty draft as zero. Zero deliberately changes the goal type.
                if (text.isEmpty() || text.equals("-") || text.equals("+")) return false;
                return super.parse(setter, text);
            }
        }, duration, v -> duration = v, 0);
        ticks.setNameKey("questweft.editor.ticks");
        group.addInt("grace", grace, v -> grace = v, 0, 0, Window.LIMIT).setNameKey("questweft.editor.grace");
        var mode = group.addEnum("comparison", comparison, v -> comparison = v,
                NameMap.of(Comparison.MINIMUM, comparison == Comparison.INVALID ? Comparison.values()
                                : new Comparison[]{Comparison.MINIMUM, Comparison.MAXIMUM, Comparison.EXACT})
                        .name(v -> Component.translatable("questweft." + v.name())).create());
        // Read the editor's private draft. Saving applies the fields in insertion order.
        group.add("preview", new StringConfig() {
            @Override public Component getStringForGUI(String ignored) {
                String resource = target.getValue();
                if (picked != null && picked.getValue() != null && !picked.getValue().isEmpty()) {
                    String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(picked.getValue().getItem()).toString();
                    resource = Picker.withSide(resource, id);
                }
                if (block != null && block.getValue() != null && block.getValue().getItem() instanceof net.minecraft.world.item.BlockItem item)
                    resource = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(item.getBlock()).toString();
                if (fluid != null && fluid.getValue() != null && !fluid.getValue().isEmpty())
                    resource = Picker.withSide(resource, net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid.getValue().getFluid()).toString());
                return terms(mode.getValue(), amount.getValue(), resource, ticks.getValue());
            }

            @Override public void addInfo(TooltipList list) {
                list.add(Component.translatable("questweft.goal", getType().getDisplayName(), getStringForGUI("")));
            }
        }, "", ignored -> {}, "").setNameKey("questweft.editor.preview").setCanEdit(false);
    }

    @Override public void writeData(CompoundTag tag, HolderLookup.Provider provider) {
        super.writeData(tag, provider);
        selection.write(tag);
        tag.putString("filter", filter);
        tag.putLong("threshold", threshold);
        tag.putInt("duration", duration);
        tag.putInt("grace", grace);
        tag.putString("comparison", comparison.name());
    }

    @Override public void readData(CompoundTag tag, HolderLookup.Provider provider) {
        super.readData(tag, provider);
        selection.read(tag);
        filter = tag.getString("filter");
        threshold = tag.contains("threshold") ? Math.max(0, tag.getLong("threshold")) : 1;
        duration = Math.max(0, tag.getInt("duration"));
        grace = Math.max(0, tag.getInt("grace"));
        comparison = tag.contains("comparison") ? Comparison.parse(tag.getString("comparison")) : Comparison.MINIMUM;
    }

    @Override public void writeNetData(RegistryFriendlyByteBuf buf) {
        super.writeNetData(buf);
        selection.write(buf);
        buf.writeUtf(filter);
        buf.writeLong(threshold);
        buf.writeInt(duration);
        buf.writeInt(grace);
        buf.writeEnum(comparison);
    }

    @Override public void readNetData(RegistryFriendlyByteBuf buf) {
        super.readNetData(buf);
        selection.read(buf);
        filter = buf.readUtf();
        threshold = Math.max(0, buf.readLong());
        duration = Math.max(0, buf.readInt());
        grace = Math.max(0, buf.readInt());
        comparison = buf.readEnum(Comparison.class);
    }
}
