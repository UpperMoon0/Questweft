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
    private static int ticks;

    @SubscribeEvent public static void client(TickEvent.ClientTickEvent event) throws Exception {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || !(mc.screen instanceof MainMenuScreen) || ++ticks != 60) return;
        Class.forName("com.refinedmods.refinedstorage.apiimpl.autocrafting.task.v6.node.CraftingNode");
        Class.forName("appeng.tile.crafting.MolecularAssemblerTileEntity");
        ClientQuestFile file = new ClientQuestFile();
        Quest quest = new Quest(new Chapter(file, new ChapterGroup(file)));
        Task shown = null;
        for (String id : new String[] {"questweft:items","questweft:compound","questweft:efficiency","questweft:hand_in", "questweft:item_throughput", "questweft:item_production","questweft_refined_storage:internal_craft","questweft_ae2:assembly",
                "questweft_refined_storage:completed_job","questweft_ae2:requested_assembly"}) {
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
            if (sustained) {
                if (copy.getMaxProgress() != 6001L) throw new AssertionError(saved);
                shown = copy;
            }
        }
        ConfigGroup root = new ConfigGroup("ftbquests");
        shown.getConfig(shown.createSubGroup(root));
        new EditConfigScreen(root).openGui();
    }
}
