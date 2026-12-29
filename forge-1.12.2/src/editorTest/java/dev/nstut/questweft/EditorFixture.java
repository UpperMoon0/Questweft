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
import com.feed_the_beast.ftbquests.quest.QuestData;
import com.feed_the_beast.ftbquests.quest.ServerQuestFile;
import dev.nstut.questweft.api.Processing;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.File;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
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
        if (Boolean.getBoolean("questweft.fullEditor")) {
            Class.forName("dev.nstut.questweft.EditorChecks").getMethod("start").invoke(null);
            return;
        }
        if (System.getProperty("questweft.diagnosticRoot") != null) {
            if (new File(System.getProperty("questweft.diagnosticRoot"), "authoring").isFile())
                Class.forName("dev.nstut.questweft.AuthorClient").getMethod("start").invoke(null);
            else DiagnosticClient.start();
            return;
        }
        if (Boolean.getBoolean("questweft.paymentTest")) {
            Minecraft.getMinecraft().gameSettings.pauseOnLostFocus = false;
            paymentWorld = "questweft-payment-" + java.util.UUID.randomUUID();
            Minecraft.getMinecraft().launchIntegratedServer(paymentWorld, paymentWorld,
                    new net.minecraft.world.WorldSettings(42L, net.minecraft.world.GameType.SURVIVAL, false, false,
                            net.minecraft.world.WorldType.FLAT));
            return;
        }
        net.minecraft.tileentity.TileEntityFurnace.class.getDeclaredMethod("questweft$smelt");
        net.minecraft.tileentity.TileEntityFurnace furnace = new net.minecraft.tileentity.TileEntityFurnace();
        furnace.setInventorySlotContents(0, new ItemStack(net.minecraft.init.Blocks.IRON_ORE));
        furnace.smeltItem();
        furnace.smeltItem();
        if (furnace.getStackInSlot(2).getItem() != Items.IRON_INGOT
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
                fields.getValue("duration").setValueFromString(null, "1200", false);
                if (fields.getValue("duration").setValueFromString(null, "-1", false)
                        || fields.getValue("duration").getInt() != 1200) throw new AssertionError("Negative duration");
                fields.getValue("grace").setValueFromString(null, "40", false);
                fields.getValue("threshold").setValueFromString(null, "128", false);
                fields.getValue("filter").setValueFromString(null, "minecraft:apple@north", false);
                ((com.feed_the_beast.ftblib.lib.config.ConfigItemStack) fields.getValue("choose_item"))
                        .setStack(new ItemStack(Items.BREAD));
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
                if (sustained && copy.getMaxProgress() != 6001L) throw new AssertionError(result);
                if (id.endsWith("items")) {
                    draft = copy.createSubGroup(display);
                    copy.getConfig(draft);
                }
                System.out.println("QUESTWEFT_CONFIG_OK " + id + " " + result);
            } finally {
                bytes.release();
                java.nio.file.Files.deleteIfExists(path.toPath());
            }
        }
        editor = new GuiEditConfig(display, (group, sender) -> saved = true);
        editor.openGui();
        if (!editor.getTitle().contains("128 items for 1200 ticks")) throw new AssertionError(editor.getTitle());
        draft.getValue("filter").setValueFromString(null, "minecraft:bread@wrong", false);
        if (!editor.getTitle().contains("face")) throw new AssertionError(editor.getTitle());
        click("buttonAccept");
        editor.onClosedByKey(1);
        if (saved || draft.getValue("threshold").getLong() != 128) throw new AssertionError("Invalid save");
        System.out.println("QUESTWEFT_INVALID_SAVE_BLOCKED");
    }

    private static ConfigGroup draft;
    private static GuiEditConfig editor;
    private static boolean saved;
    private static int frames;

    private static void click(String button) throws Exception {
        java.lang.reflect.Field field = GuiEditConfig.class.getDeclaredField(button);
        field.setAccessible(true);
        ((com.feed_the_beast.ftblib.lib.gui.Button) field.get(editor))
                .onClicked(com.feed_the_beast.ftblib.lib.util.misc.MouseButton.LEFT);
    }

    @SubscribeEvent public static void capture(TickEvent.ClientTickEvent event) throws Exception {
        if (editor == null || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        int frame = ++frames;
        if (frame == 12 || frame == 30 || frame == 52) {
            net.minecraft.util.ScreenShotHelper.saveScreenshot(mc.gameDir, "editor-" + frame + ".png",
                    mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        }
        if (frame == 14) {
            draft.getValue("filter").setValueFromString(null, "minecraft:bread@north", false);
            editor.refreshWidgets();
        }
        if (frame == 4 || frame == 20 || frame == 40) org.lwjgl.input.Mouse.setCursorPosition(5, 5);
        if (frame == 32) {
            mc.gameSettings.guiScale = 1;
            mc.displayGuiScreen(mc.currentScreen);
        }
        if (frame == 55) {
            click("buttonAccept");
            if (!saved) throw new AssertionError("Valid save refused");
            System.out.println("QUESTWEFT_EDITOR_ACCEPTED " + editor.getTitle());
            mc.shutdown();
        }
    }

    // Opt in only on a disposable development client with an isolated game directory.
    private static String paymentWorld;
    private static boolean attempted;
    private static int serverTicks;

    @SubscribeEvent public static void server(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || attempted || paymentWorld == null) return;
        MinecraftServer server =
                net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null || !paymentWorld.equals(server.getFolderName())
                || server.getPlayerList().getPlayers().isEmpty()) return;
        if (++serverTicks < 40) return;
        attempted = true;
        EntityPlayerMP player = server.getPlayerList().getPlayers().get(0);
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        QuestData data = file.getData(player);
        if (data == null || player.isCreative() || player.isSpectator()) throw new AssertionError("No survival team");
        Chapter chapter = new Chapter(file);
        chapter.id = 0x65100001;
        Quest quest = new Quest(chapter);
        quest.id = 0x65100002;
        String id = "questweft:hand_in";
        Task order = TaskType.createTask(quest, id);
        order.id = 0x65100003;
        NBTTagCompound settings = new NBTTagCompound();
        settings.setString("output", "minecraft:bread");
        settings.setLong("count", 4L);
        order.readData(settings);
        file.chapters.add(chapter);
        chapter.quests.add(quest);
        quest.tasks.add(order);
        file.refreshIDMap();
        data.createTaskData(order);
        net.minecraft.util.math.BlockPos pos = player.getPosition().up(3);
        player.world.setBlockState(pos, net.minecraft.init.Blocks.CHEST.getDefaultState());
        TileEntity terminal = player.world.getTileEntity(pos);
        if (terminal == null || !Bindings.of(server).bind(data.getTeamUID(), terminal, true))
            throw new AssertionError("Missing terminal");
        ItemStack bread = new ItemStack(Items.BREAD, 6);
        player.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, bread);
        java.util.function.IntConsumer pay = amount ->
                server.getCommandManager().executeCommand(player, "questweft deliver " + amount);
        if (player.canUseCommand(2, "questweft") || server.getCommandManager().executeCommand(player,
                "questweft unbind " + player.getName()) != 0 || Bindings.of(server).terminal(data.getTeamUID()) != terminal)
            throw new AssertionError("Non-operator could change admin binding");
        pay.accept(5);
        if (bread.getCount() != 6 || data.getTaskData(order).progress != 0) throw new AssertionError("Overpayment");
        pay.accept(2);
        if (bread.getCount() != 4 || data.getTaskData(order).progress != 2) throw new AssertionError("Partial payment");
        Object token = new Object();
        if (Processing.surrender(terminal, id, new Object(), new ItemStack(Items.BREAD), () -> false)
                || data.getTaskData(order).progress != 2) throw new AssertionError("Failed debit credited");
        ItemStack offer = new ItemStack(Items.BREAD);
        java.util.function.BooleanSupplier debit = () -> { bread.shrink(1); return true; };
        if (!Processing.surrender(terminal, id, token, offer, debit)
                || Processing.surrender(terminal, id, token, offer, debit)
                || bread.getCount() != 3 || data.getTaskData(order).progress != 3)
            throw new AssertionError("Duplicate transaction");
        pay.accept(1);
        pay.accept(1);
        if (bread.getCount() != 2 || data.getTaskData(order).progress != 4 || !data.getTaskData(order).isComplete())
            throw new AssertionError("Completed order");
        System.out.println("QUESTWEFT_PAYMENT_12_OK 6 offered, 4 paid, 2 retained, duplicate and overpayment rejected");
    }
}
