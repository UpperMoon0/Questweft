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
        Quest quest = new Quest(new Chapter(new ClientQuestFile()));
        ConfigGroup display = ConfigGroup.newGroup("ftbquests");
        for (String id : new String[]{"questweft:compound", "questweft:items"}) {
            Task task = TaskType.createTask(quest, id);
            ConfigGroup fields = task.createSubGroup(ConfigGroup.newGroup("ftbquests"));
            task.getConfig(fields);
            if (id.endsWith("items")) {
                fields.getValue("grace").setValueFromString(null, "40", false);
                fields.getValue("threshold").setValueFromString(null, "128", false);
                fields.getValue("filter").setValueFromString(null, "minecraft:bread", false);
            } else {
                fields.getValue("members").setValueFromString(null, "1234 5678", false);
                fields.getValue("required").setValueFromString(null, "1", false);
            }
            NBTTagCompound saved = new NBTTagCompound();
            task.writeData(saved);
            if (id.endsWith("items") ? saved.getLong("threshold") != 128 || saved.getInteger("grace") != 40 : saved.getInteger("required") != 1)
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
                if (id.endsWith("items")) copy.getConfig(copy.createSubGroup(display));
                System.out.println("QUESTWEFT_CONFIG_OK " + id);
            } finally {
                bytes.release();
                java.nio.file.Files.deleteIfExists(path.toPath());
            }
        }
        new GuiEditConfig(display, (group, sender) -> {}).openGui();
    }
}
