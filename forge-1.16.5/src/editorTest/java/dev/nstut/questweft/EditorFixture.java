package dev.nstut.questweft;
import dev.ftb.mods.ftblibrary.config.*;
import dev.ftb.mods.ftblibrary.config.ui.EditConfigScreen;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.MainMenuScreen;
import net.minecraft.nbt.*;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.TickEvent;
import io.netty.buffer.Unpooled;
import java.io.File;

@Mod.EventBusSubscriber(modid="questweft", value=Dist.CLIENT)
public final class EditorFixture {
    private static int ticks, capture;

    private static ConfigValue<?> field(ConfigGroup group, String key) {
        for (ConfigValue<?> field : group.getValues()) if (field.id.equals(key)) return field;
        throw new AssertionError("No " + key);
    }

    private static void checkObservationPackets() {
        java.util.UUID team = new java.util.UUID(2, 10);
        for (Observation.Status status : Observation.Status.values()) {
            PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
            try {
                long value = status == Observation.Status.VALUE ? 0 : -1;
                new Observation.Reply(35L, team, status, value, 39, 1, 987).encode(buf);
                Observation.Reply copy = Observation.Reply.decode(buf);
                if (copy.task != 35L || !copy.team.equals(team) || copy.status != status
                        || copy.value != value || copy.generation != 987 || copy.graceLeft(60) != 59
                        || copy.remaining(100) != 61 || buf.readableBytes() != 0)
                    throw new AssertionError("Observation round trip " + status);
            } finally {
                buf.release();
            }
        }
        System.out.println("QUESTWEFT_OBSERVATION_PACKETS_OK");
    }

    private static void checkDraft(Task task, ConfigGroup root, ConfigGroup fields) {
        EditorDraft preview = (EditorDraft) field(fields, "preview");
        if (preview.ticks.parse(null, "") || preview.ticks.parse(null, "-") || preview.ticks.parse(null, "-1")
                || preview.ticks.parse(null, "2147483648") || preview.ticks.parse(null, "4294967296")
                || preview.amount.parse(null, "64 RPM") || preview.ticks.value != 1200 || preview.amount.value != 64)
            throw new AssertionError("Invalid units or duration accepted");
        if (!preview.amount.parse(n -> { if (n != 10) throw new AssertionError("Octal input"); }, "010")
                || preview.amount.parse(null, "0x40") || preview.amount.parse(null, "9223372036854775808"))
            throw new AssertionError("Decimal threshold checks");
        CompoundNBT before = new CompoundNBT();
        task.writeData(before);
        preview.ticks.setCurrentValue(0);
        String once = preview.fullPreview().getString();
        if (!once.contains("once") || !once.contains("bread@north") || !once.contains("64 items"))
            throw new AssertionError("One-time preview " + once);
        preview.ticks.setCurrentValue(1200);
        String sustained = preview.fullPreview().getString();
        net.minecraft.util.text.ITextComponent row = preview.getStringForGUI("");
        if (!row.getString().contains("1200 ticks") || Minecraft.getInstance().font.width(row) > 150)
            throw new AssertionError("Cropped legacy preview " + row.getString());
        if (!sustained.contains("1200 ticks") || sustained.contains("once"))
            throw new AssertionError("Sustained preview " + sustained);
        StringConfig target = (StringConfig) field(fields, "filter");
        target.setCurrentValue("minecraft:apple@invalid");
        if (!EditorDraft.invalid(root)) throw new AssertionError("Invalid face accepted");
        root.save(true);
        CompoundNBT blocked = new CompoundNBT();
        task.writeData(blocked);
        if (!before.equals(blocked)) throw new AssertionError("Invalid draft applied");
        target.setCurrentValue("minecraft:apple@north");
        root.save(false);
        CompoundNBT cancelled = new CompoundNBT();
        task.writeData(cancelled);
        if (!before.equals(cancelled) || !sustained.equals(preview.fullPreview().getString()))
            throw new AssertionError("Cancel or error discarded other fields");
        System.out.println("QUESTWEFT_PREVIEW_OK " + once + " / " + sustained);
    }


    @SubscribeEvent public static void client(TickEvent.ClientTickEvent event) throws Exception {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END) return;
        if (capture > 0) {
            ++capture;
            if (capture == 30 || capture == 90) {
                mc.options.guiScale = capture == 30 ? 1 : 2;
                mc.resizeDisplay();
            }
            if (capture == 75 || capture == 140) {
                net.minecraft.util.ScreenShotHelper.grab(mc.gameDirectory, "objective-" + mc.options.guiScale + ".png",
                        mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.getMainRenderTarget(),
                        message -> System.out.println("QUESTWEFT_LAYOUT " + message.getString()));
            }
            if (capture == 150) EditorInteraction.showInvalidNumber();
            if (capture == 175) {
                net.minecraft.util.ScreenShotHelper.grab(mc.gameDirectory, "invalid-number-" + mc.options.guiScale + ".png",
                        mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.getMainRenderTarget(),
                        message -> System.out.println("QUESTWEFT_LAYOUT " + message.getString()));
            }
            if (capture == 205) mc.stop();
            return;
        }
        if (!(mc.screen instanceof MainMenuScreen) || ++ticks != 60) return;
        checkObservationPackets();
        boolean standalone = "1".equals(System.getenv("QUESTWEFT_CAPTURE_EDITOR"));
        if (!standalone) {
            Class.forName("com.refinedmods.refinedstorage.apiimpl.autocrafting.task.v6.node.CraftingNode");
            Class.forName("appeng.tile.crafting.MolecularAssemblerTileEntity");
        }
        ClientQuestFile file = new ClientQuestFile();
        Chapter chapter = new Chapter(file, new ChapterGroup(file));
        if (standalone) EditorInteraction.run(chapter);
        Quest quest = new Quest(chapter);
        Task shown = null;
        for (String id : new String[] {"questweft:items","questweft:compound","questweft:efficiency","questweft:hand_in", "questweft:item_throughput", "questweft:item_production","questweft_refined_storage:internal_craft","questweft_ae2:assembly",
                "questweft_refined_storage:completed_job","questweft_ae2:requested_assembly"}) {
            if (standalone && !id.startsWith("questweft:")) continue;
            boolean sustained = id.equals("questweft:item_production");
            Task target = TaskType.createTask(quest,id);
            ConfigGroup root = new ConfigGroup("ftbquests");
            ConfigGroup fields = target.createSubGroup(root);
            target.getConfig(fields);
            for (ConfigValue field : fields.getValues()) {
                switch(field.id) {
                    case "filter": field.value = "minecraft:apple@north"; break;
                    case "choose_item": field.value = new net.minecraft.item.ItemStack(net.minecraft.item.Items.BREAD); break;
                    case "threshold": field.value = 64L; break;
                    case "grace": field.value = 40; break;
                    case "duration": field.value = 1200; break;
                    case "members": field.value = "2345 6789"; break;
                    case "required": field.value = 1; break;
                    case "output": field.value = "minecraft:stick"; break;
                    case "count": field.value = 32L; break;
                    case "batches": field.value = 3; break;
                    case "sustain": field.value = sustained ? 6000 : 0; break;
                    case "best": field.value = id.endsWith("throughput"); break;
                    case "consecutive": field.value = !sustained && !id.endsWith("throughput"); break;
                    case "renew": field.value = true; break;
                    case "window": field.value = 1200; break;
                }
            }
            if (id.equals("questweft:items")) checkDraft(target, root, fields);
            root.save(true);
            CompoundNBT data = new CompoundNBT();
            target.writeData(data);
            boolean valid;
            if (id.endsWith("items")) {
                valid = data.getLong("threshold") == 64 && data.getInt("duration") == 1200 && data.getInt("grace") == 40
                        && "minecraft:bread@north".equals(data.getString("filter"));
            } else if (id.endsWith("compound")) {
                valid = data.getInt("required") == 1 && "2345 6789".equals(data.getString("members"));
            } else if (id.endsWith("hand_in") || id.endsWith("throughput")) {
                valid = data.getLong("count") == 32 && "minecraft:stick".equals(data.getString("output"))
                        && data.getBoolean("best") == id.endsWith("throughput") && !data.getBoolean("consecutive")
                        && data.getBoolean("renew") && data.getInt("window") == (id.endsWith("hand_in") ? 0 : 1200);
            } else if (id.endsWith("efficiency")) {
                valid = data.getLong("count") == 32 && data.getInt("window") == 0 && data.getInt("batches") == 1
                        && data.getInt("sustain") == 0 && data.getString("output").isEmpty();
            } else {
                valid = data.getBoolean("consecutive") == !sustained
                        && data.getInt("sustain") == (sustained ? 6000 : 0)
                        && data.getInt("window") == 1200 && data.getInt("batches") == 3
                        && data.getLong("count") == 32 && data.getBoolean("renew")
                        && "minecraft:stick".equals(data.getString("output"));
            }
            if (!valid)
                throw new AssertionError(data.toString());
            File path = new File(id.replace(':', '_')+".nbt");
            CompressedStreamTools.writeCompressed(data, path);
            Task next = TaskType.createTask(quest,id);
            next.readData(CompressedStreamTools.readCompressed(path));
            PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
            Task copy = TaskType.createTask(quest, id);
            try {
                next.writeNetData(packet);
                copy.readNetData(packet);
                if (packet.readableBytes() != 0) throw new AssertionError("Unread bytes");
            } finally {
                packet.release();
            }
            CompoundNBT saved = new CompoundNBT();
            copy.writeData(saved);
            if (!data.equals(saved)) throw new AssertionError(data+" != "+saved);
            System.out.println("QUESTWEFT_CONFIG_OK "+id+" "+saved);
            if (id.equals("questweft:items")) {
                EditorDraft preview = (EditorDraft) field(fields, "preview");
                if (!((MeasurementTask) copy).fullObjective().getString().endsWith(preview.fullPreview().getString()))
                    throw new AssertionError("Reopened objective differs from preview");
                if (standalone) shown = copy;
            }
            if (sustained) {
                if (copy.getMaxProgress() != 6001L) throw new AssertionError(saved);
                if (!standalone) shown = copy;
            }
        }
        ConfigGroup root = new ConfigGroup("ftbquests");
        shown.getConfig(shown.createSubGroup(root));
        new EditConfigScreen(root).openGui();
        if (standalone) capture = 1;
    }
}
