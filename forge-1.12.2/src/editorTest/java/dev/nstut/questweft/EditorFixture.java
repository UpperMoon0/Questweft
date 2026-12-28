package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.ConfigGroup;
import com.feed_the_beast.ftblib.lib.gui.misc.GuiEditConfig;
import com.feed_the_beast.ftblib.lib.io.DataIn;
import com.feed_the_beast.ftblib.lib.io.DataOut;
import com.feed_the_beast.ftbquests.client.ClientQuestFile;
import com.feed_the_beast.ftbquests.quest.Chapter;
import com.feed_the_beast.ftbquests.quest.Quest;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.File;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

@Mod.EventBusSubscriber(modid = "questweft", value = Side.CLIENT)
public final class EditorFixture {
    private static int ticks;
    @SubscribeEvent public static void client(TickEvent.ClientTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || !(Minecraft.getMinecraft().currentScreen instanceof GuiMainMenu)
                || ++ticks != 60) return;
        net.minecraft.tileentity.TileEntityFurnace.class.getDeclaredMethod("questweft$smelt");
        net.minecraft.tileentity.TileEntityFurnace furnace = new net.minecraft.tileentity.TileEntityFurnace();
        furnace.setInventorySlotContents(0, new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.IRON_ORE));
        furnace.smeltItem();
        furnace.smeltItem();
        if (furnace.getStackInSlot(2).getItem() != net.minecraft.init.Items.IRON_INGOT
                || furnace.getStackInSlot(2).getCount() != 1) throw new AssertionError("Legacy smelt");
        System.out.println("Questweft legacy transformed furnace passed");
        Quest quest = new Quest(new Chapter(new ClientQuestFile()));
        ConfigGroup display = ConfigGroup.newGroup("ftbquests");
        for (String id : new String[]{"questweft:hand_in", "questweft:item_throughput", "questweft:item_production", "questweft:fluid_production", "questweft:efficiency", "questweft:compound", "questweft:items"}) {
            boolean sustained = id.equals("questweft:item_production");
            boolean intervals = id.equals("questweft:fluid_production");
            Task task = TaskType.createTask(quest, id);
            ConfigGroup fields = task.createSubGroup(ConfigGroup.newGroup("ftbquests"));
            task.getConfig(fields);
            if (id.endsWith("hand_in") || id.endsWith("throughput")) {
                fields.getValue("count").setValueFromString(null, "32", false);
                fields.getValue("output").setValueFromString(null, "minecraft:bread", false);
                if (id.endsWith("throughput")) {
                    fields.getValue("window").setValueFromString(null, "1200", false);
                    fields.getValue("best").setValueFromString(null, "true", false);
                }
            } else if (id.endsWith("items")) {
                fields.getValue("grace").setValueFromString(null, "40", false);
                fields.getValue("threshold").setValueFromString(null, "128", false);
                fields.getValue("filter").setValueFromString(null, "minecraft:apple@north", false);
                ((com.feed_the_beast.ftblib.lib.config.ConfigItemStack) fields.getValue("choose_item"))
                        .setStack(new net.minecraft.item.ItemStack(net.minecraft.init.Items.BREAD));
            } else if (id.endsWith("production") || id.endsWith("efficiency")) {
                fields.getValue("count").setValueFromString(null, "7500", false);
                if (id.endsWith("production")) fields.getValue("window").setValueFromString(null, "1200", false);
                if (sustained || intervals) {
                    fields.getValue("batches").setValueFromString(null, "3", false);
                    fields.getValue("consecutive").setValueFromString(null, "true", false);
                    if (sustained) fields.getValue("sustain").setValueFromString(null, "6000", false);
                }
            } else {
                fields.getValue("members").setValueFromString(null, "1234 5678", false);
                fields.getValue("required").setValueFromString(null, "1", false);
            }
            NBTTagCompound saved = new NBTTagCompound();
            task.writeData(saved);
            if (id.endsWith("hand_in") || id.endsWith("throughput") ?
                    saved.getLong("count") != 32 || !saved.getString("output").equals("minecraft:bread")
                    || saved.getBoolean("best") != id.endsWith("throughput") || saved.getInteger("window") != (id.endsWith("hand_in") ? 0 : 1200) :
                    id.endsWith("items") ? !"minecraft:bread@north".equals(saved.getString("filter")) || saved.getLong("threshold") != 128 || saved.getInteger("grace") != 40 :
                    id.endsWith("compound") ? saved.getInteger("required") != 1 :
                    saved.getBoolean("consecutive") != intervals || saved.getLong("count") != 7500
                    || saved.getInteger("window") != (sustained || intervals ? 1200 : 0)
                    || saved.getInteger("batches") != (sustained || intervals ? 3 : 1)
                    || saved.getInteger("sustain") != (sustained ? 6000 : 0))
                throw new AssertionError(saved);
            File path = File.createTempFile("questweft-fixture", ".nbt");
            ByteBuf bytes = Unpooled.buffer();
            try {
                CompressedStreamTools.write(saved, path);
                Task loaded = TaskType.createTask(quest, id);
                loaded.readData(CompressedStreamTools.read(path));
                loaded.writeNetData(new DataOut(bytes));
                Task copy = TaskType.createTask(quest, id);
                copy.readNetData(new DataIn(bytes));
                NBTTagCompound result = new NBTTagCompound();
                copy.writeData(result);
                if (bytes.isReadable() || !result.equals(saved)) throw new AssertionError(result);
                if (sustained) {
                    if (copy.getMaxProgress() != 6001L) throw new AssertionError(result);
                    copy.getConfig(copy.createSubGroup(display));
                }
                System.out.println("QUESTWEFT_CONFIG_OK " + id + " " + result);
            } finally {
                bytes.release();
                java.nio.file.Files.deleteIfExists(path.toPath());
            }
        }
        new GuiEditConfig(display, (group, sender) -> {}).openGui();
    }
}
