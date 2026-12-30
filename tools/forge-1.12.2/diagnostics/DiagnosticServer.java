package dev.nstut.questweft;

import com.feed_the_beast.ftbquests.quest.*;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import com.feed_the_beast.ftbquests.quest.task.Task;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.Locale;
import com.feed_the_beast.ftblib.lib.util.NBTUtils;
import net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

@Mod(modid = "qwdiagnostic", name = "Questweft diagnostic fixture", version = "0.0.1",
        acceptableRemoteVersions = "*", dependencies = "required-after:questweft")
@Mod.EventBusSubscriber(modid = "qwdiagnostic")
public final class DiagnosticServer {
    private static final int ID = 0x654003;
    private static final BlockPos FAR = new BlockPos(20000, 80, 20000);
    private static BlockPos NEAR;
    private static TileEntityChest other;
    private static int stage;
    private static boolean initialized;
    private static int idle;
    private static void check(boolean ok) { if (!ok) throw new AssertionError("Diagnostic stage " + stage); }

    @Mod.EventHandler public void prepare(FMLServerAboutToStartEvent event) {
        if (!new File("disposable-diagnostics").isFile() || new File("world/level.dat").exists()) return;
        check(event.getServer().isDedicatedServer() && !event.getServer().isServerInOnlineMode());
        seed("alpha", 31, "WeftA");
        seed("rival", 32, "WeftB");
    }

    private static UUID id(String key) {
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    private static void seed(String team, int number, String name) {
        File root = new File("world/data/ftb_lib");
        new File(root, "teams").mkdirs();
        new File(root, "players").mkdirs();
        NBTTagCompound group = new NBTTagCompound();
        group.setString("ID", team);
        group.setShort("UID", (short) number);
        group.setString("Type", "server");
        NBTUtils.writeNBT(new File(root, "teams/" + team + ".dat"), group);
        NBTTagCompound member = new NBTTagCompound();
        member.setString("Name", name);
        member.setString("UUID", id("OfflinePlayer:" + name).toString());
        member.setString("TeamID", team);
        NBTUtils.writeNBT(new File(root, "players/" + name.toLowerCase(Locale.ROOT) + ".dat"), member);
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (new File("authoring").isFile() || new File("repairs").isFile() || event.phase != TickEvent.Phase.END || !new File("disposable-diagnostics").isFile()) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        check(server.isDedicatedServer() && !server.isServerInOnlineMode());
        WorldServer world = server.getWorld(0);
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (file == null) return;
        if (!initialized) {
            NEAR = world.getSpawnPoint().up(4);
            dev.nstut.questweft.api.StockIdentity.register(TileEntityChest.class,
                    (tile, view) -> other == null ? view : other);
            if (file.getTask(ID) == null) {
                check(file.chapters.isEmpty());
                Chapter chapter = new Chapter(file);
                chapter.id = ID - 2;
                Quest quest = new Quest(chapter);
                quest.id = ID - 1;
                Task task = TaskType.createTask(quest, "questweft:items");
                task.id = ID;
                NBTTagCompound tag = new NBTTagCompound();
                tag.setString("filter", "minecraft:bread");
                tag.setInteger("duration", 1200);
                tag.setInteger("grace", 10);
                tag.setLong("threshold", 8);
                task.readData(tag);
                Quest prerequisite = new Quest(chapter);
                prerequisite.id = ID + 1;
                Task required = TaskType.createTask(prerequisite, "questweft:items");
                required.id = ID + 2;
                prerequisite.tasks.add(required);
                quest.dependencies.add(prerequisite);
                Task rate = TaskType.createTask(quest, "questweft:item_production");
                rate.id = ID + 3;
                NBTTagCompound window = new NBTTagCompound();
                window.setInteger("window", 20);
                window.setLong("count", 50);
                rate.readData(window);
                file.chapters.add(chapter);
                chapter.quests.add(prerequisite);
                quest.tasks.add(rate);
                chapter.quests.add(quest);
                quest.tasks.add(task);
                file.refreshIDMap();
                for (QuestData team : file.getAllData()) {
                    team.createTaskData(task);
                    team.createTaskData(required);
                    team.createTaskData(rate);
                    if (team.getTeamUID() == 32) team.getTaskData(required).setProgress(1);
                }
                file.saveNow();
            }
            initialized = true;
            System.out.println("DIAG_READY");
        }
        if (new File("finish").isFile()) {
            if (server.getPlayerList().getPlayers().isEmpty() && ++idle > 30) {
                check(Bindings.of(server).subscriptions.size() == 0);
                System.out.println("DIAG_IDLE_OK");
                server.initiateShutdown();
            }
            return;
        }
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            UUID id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + player.getName()).getBytes(StandardCharsets.UTF_8));
            check(player.getUniqueID().equals(id) && !player.canUseCommand(2, "questweft"));
            QuestData team = file.getData(player);
            if (team == null) continue;
            check(!world.isBlockLoaded(FAR, false));
            if (player.getName().equals("WeftB")) {
                check(team.getTeamUID() == 32);
                check(team.getTaskData(file.getTask(ID)).progress == 0);
                continue;
            }
            if (!player.getName().equals("WeftA") || !new File("step-" + stage).isFile()) continue;
            check(team.getTeamUID() == 31);
            Bindings state = Bindings.of(server);
            short uid = team.getTeamUID();
            switch (stage) {
                case 0: team.getTaskData(file.getTask(ID + 2)).setProgress(1); break;
                case 1: check(state.add(uid, new Bindings.Target(0, FAR, "minecraft:chest"))); break;
                case 2:
                    state.unbind(uid);
                    world.setBlockState(NEAR, Blocks.CHEST.getDefaultState());
                    check(state.bind(uid, world.getTileEntity(NEAR), true));
                    break;
                case 3:
                    world.setBlockState(NEAR.east(3), Blocks.CHEST.getDefaultState());
                    other = (TileEntityChest) world.getTileEntity(NEAR.east(3));
                    check(state.bind((short)32, other, true));
                    break;
                case 4:
                    other = null;
                    state.unbind((short)32);
                    // Fall through to update the repaired target.
                case 5: case 6: case 7:
                    int amount = stage == 4 ? 3 : stage == 6 ? 1 : 8;
                    ((TileEntityChest)world.getTileEntity(NEAR)).setInventorySlotContents(0, new ItemStack(Items.BREAD, amount));
                    break;
                default: return;
            }
            System.out.println("DIAG_STAGE " + stage++ + " " + id + " team=" + uid
                    + " progress=" + team.getTaskData(file.getTask(ID)).progress);
        }
    }
}
