package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftblibrary.ui.Button;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.nio.file.*;

@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class LoopbackClient {
    private static int index, step, ticks;
    private static QuestScreen book;
    private static Button target;
    private static int clicks;
    private static boolean chosen;
    private static void point(Minecraft mc, String metric) throws Exception {
        var win = mc.getWindow();
        var menu = book.getContextMenu().orElseThrow();
        var choices = menu.getWidgets().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
        for (var button : choices) {
            if (button.getX() < 0 || button.getY() < 0 || button.getX()+button.getWidth() > win.getGuiScaledWidth()
                    || button.getY()+button.getHeight() > win.getGuiScaledHeight())
                throw new AssertionError("Offscreen row " + button.getTitle().getString() + " at " + button.getX()+","+button.getY());
        }
        var key = ResourceLocation.parse(metric);
        String name = TaskTypes.TYPES.get(key).getDisplayName().getString();
        String group = net.minecraft.network.chat.Component.translatable("questweft.menu." + key.getNamespace()).getString();
        String next = net.minecraft.network.chat.Component.translatable("questweft.menu.next").getString();
        if (++clicks>15) throw new AssertionError("Unreachable " + name);
        String want = clicks == 1 ? group : name;
        target = choices.stream().filter(b -> b.getTitle().getString().equals(want)).findFirst().orElseGet(
                () -> choices.stream().filter(b -> b.getTitle().getString().equals(next)).findFirst().orElseThrow());
        chosen = clicks > 1 && target.getTitle().getString().equals(name);
        double x = (target.getX()+target.getWidth()*0.5)*win.getScreenWidth()/win.getGuiScaledWidth();
        double y = (target.getY()+target.getHeight()*0.5)*win.getScreenHeight()/win.getGuiScaledHeight();
        var move = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
        move.setAccessible(true);
        move.invoke(mc.mouseHandler, win.getWindow(), x, y);
        System.out.println("EDIT_POINTER " + metric + " " + win.getGuiScaledWidth()+"x"+win.getGuiScaledHeight()
                + " rows="+choices.size()+" at="+target.getX()+","+target.getY()+" "+target.getTitle().getString());
    }

    static void place(Minecraft mc, Chapter chapter) throws Exception {
        if (chapter.getQuests().size() != index || ticks++ < 9) return;
        ticks = 0;
        String metric = Loopback.METRICS.get(index);
        System.out.println("EDIT_MENU " + metric + " " + step);
        switch (step) {
            case 0 -> {
                book = ClientQuestFile.openGui();
                book.selectChapter(chapter);
            }
            case 1 -> {
                var win = mc.getWindow();
                var move = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
                move.setAccessible(true);
                move.invoke(mc.mouseHandler, win.getWindow(), win.getScreenWidth() * (0.32 + 0.16 * (index % 4)),
                        win.getScreenHeight() * (index < 4 ? 0.34 : 0.68));
            }
            case 2 -> {
                if (!book.questPanel.isMouseOver() || !book.questPanel.mousePressed(MouseButton.RIGHT))
                    throw new AssertionError("No quest panel");
                book.questPanel.mouseReleased(MouseButton.RIGHT);
            }
            case 3 -> point(mc, metric);
            case 4 -> {
                if (index == 0 || metric.endsWith(":rpm") || metric.endsWith(":disk_percent")) {
                    String label = "menu-" + index + "-" + clicks;
                    net.minecraft.client.Screenshot.grab(mc.gameDirectory, label + ".png", mc.getMainRenderTarget(),
                            text -> System.out.println("EDIT_CAPTURE " + text.getString()));
                }
                if (!target.isMouseOver() || !book.mousePressed(MouseButton.LEFT))
                    throw new AssertionError("Missed " + target.getTitle().getString());
                book.mouseReleased(MouseButton.LEFT);
                if (!chosen) { step = 3; return; }
                clicks = 0;
            }
            case 5 -> {
                String item = switch (metric) {
                    case "questweft:items" -> "minecraft:bread";
                    case "questweft:infrastructure" -> "minecraft:barrel";
                    case "questweft_create:rpm" -> "create:millstone";
                    case "questweft_mekanism:machine_active" -> "mekanism:basic_smelting_factory";
                    case "questweft_refined_storage:disk_percent" -> "refinedstorage:1k_storage_disk";
                    default -> "";
                };
                String invalid = switch (metric) {
                    case "questweft:items" -> "minecraft:bread@invalid";
                    case "questweft:infrastructure" -> "minecraft:stone";
                    case "questweft_create:rpm", "questweft_mekanism:machine_active" -> item + "@north";
                    default -> "minecraft:bread";
                };
                boolean block = !item.isEmpty() && !metric.endsWith(":items") && !metric.endsWith(":disk_percent");
                String picker = item.isEmpty() ? "" : block ? "choose_block" : "choose_item";
                var terms = EditorInteraction.fill(metric, invalid, picker, item, java.util.List.of());
                String name = TaskTypes.TYPES.get(ResourceLocation.parse(metric)).getDisplayName().getString();
                String preview = net.minecraft.network.chat.Component.translatable("questweft.goal", name, terms).getString();
                Files.createDirectories(Loopback.ROOT.resolve("previews"));
                Files.writeString(Loopback.preview(metric), preview, StandardOpenOption.CREATE_NEW);
                System.out.println("EDIT_SEND " + metric + " " + preview);
                index++;
            }
        }
        step = (step + 1) % 6;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) throws Exception {
        var mc = Minecraft.getInstance();
        var file = ClientQuestFile.INSTANCE;
        if (mc.player == null || mc.level == null || file == null || file.selfTeamData == null) return;
        var chapter = file.getChapter(Loopback.ID);
        if (chapter == null) return;
        if (!Loopback.RESTART && index < Loopback.METRICS.size()) {
            if (Files.exists(Loopback.ROOT.resolve("operator")) && file.canEdit()) place(mc, chapter);
            return;
        }
        if (chapter.getQuests().size() != Loopback.METRICS.size()) return;
        if (!Files.exists(Loopback.ROOT.resolve("synced"))) {
            for (String metric : Loopback.METRICS) {
                var task = Loopback.find(chapter, metric);
                String preview = Files.readString(Loopback.preview(metric));
                if (!preview.equals(task.getAltTitle().getString()) || task.getMaxProgress() != 1200)
                    throw new AssertionError("Preview mismatch: " + preview + " vs " + task.getAltTitle().getString());
                System.out.println("EDIT_RECEIVED " + mc.getUser().getName() + " " + metric + " " + preview);
            }
            workshop(chapter, mc.level.registryAccess());
            Files.createFile(Loopback.ROOT.resolve("synced"));
        }
        if (!Loopback.RESTART) return;
        for (int i = 0; i < Loopback.METRICS.size() * 2; i++) {
            var marker = Loopback.ROOT.resolve("active-" + i);
            var seen = Loopback.ROOT.resolve("seen-" + i);
            if (!Files.exists(marker) || Files.exists(seen)) continue;
            var metric = Loopback.METRICS.get(i / 2);
            var task = Loopback.find(chapter, metric);
            var n = file.selfTeamData.getProgress(task);
            if (i % 2 == 0 ? n != 0 : n <= 0) return;
            var tooltip = new dev.ftb.mods.ftblibrary.util.TooltipList();
            task.addMouseOverText(tooltip, file.selfTeamData);
            var lines = tooltip.getLines().stream().map(net.minecraft.network.chat.Component::getString).toList();
            String expected = switch (i) {
                case 0 -> "Current 32 ";
                case 1 -> "Current 34 ";
                case 2 -> "No reading.";
                case 4, 6 -> "Network unavailable.";
                case 8 -> "Current 16 ";
                case 9 -> "Current 64 ";
                case 10 -> "Current 0 ";
                case 12 -> "Current 0%";
                case 13 -> "Current 50%";
                default -> "Current 1 ";
            };
            if (lines.stream().noneMatch(l -> l.startsWith(expected))) {
                if (mc.player.tickCount % 40 == 0) System.out.println("EDIT_WAIT " + i + " " + lines);
                return;
            }
            System.out.println("EDIT_READING " + metric + " phase=" + i + " progress=" + n + " " + lines);
            Files.createFile(seen);
        }
    }

    private static void workshop(dev.ftb.mods.ftbquests.quest.Chapter chapter, net.minecraft.core.RegistryAccess access) {
        var type = dev.ftb.mods.ftbquests.quest.task.TaskTypes.TYPES.get(net.minecraft.resources.ResourceLocation.parse("weftworkshop:occupied_slot"));
        if (type == null) return;
        var quest = chapter.getQuests().getFirst();
        var task = type.createTask(0x7F00B, quest);
        var root = new dev.ftb.mods.ftblibrary.config.ConfigGroup("ftbquests");
        var fields = task.createSubGroup(root);
        task.fillConfigGroup(fields);
        fields.getValues().removeIf(v -> v.getPath().endsWith(".title"));
        var choice = (dev.ftb.mods.ftblibrary.config.EnumConfig<String>) fields.getValues().stream()
                .filter(v -> v.id.equals("choose_resource")).findFirst().orElseThrow();
        var sample = (dev.ftb.mods.ftblibrary.config.IntConfig) fields.getValues().stream()
                .filter(v -> v.id.equals("sampling")).findFirst().orElseThrow();
        if (Picker.error(fields).isEmpty()) throw new AssertionError("Missing slot validated");
        choice.setCurrentValue("27");
        sample.setCurrentValue(7);
        if (Picker.error(fields).isPresent()) throw new AssertionError("Valid slot rejected");
        root.save(false);
        if (task.autoSubmitOnPlayerTick() != 10) throw new AssertionError("Cancelled sampling persisted");
        choice.setCurrentValue("27");
        sample.setCurrentValue(7);
        root.save(true);
        var tag = new net.minecraft.nbt.CompoundTag();
        task.writeData(tag, access);
        var copy = type.createTask(0x7F00C, quest);
        copy.readData(tag, access);
        if (copy.autoSubmitOnPlayerTick() != 7 || !copy.getAltTitle().getString().contains("27"))
            throw new AssertionError("Lost custom config " + copy.getAltTitle());
        System.out.println("EDIT_WORKSHOP slot=27 blank=rejected cancel=10 save=7 reload=7");
    }
}
