package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.EnumTristate;
import com.feed_the_beast.ftbquests.quest.*;
import com.feed_the_beast.ftbquests.quest.reward.*;
import com.feed_the_beast.ftbquests.quest.task.*;
import com.raoulvdberge.refinedstorage.RSBlocks;
import com.raoulvdberge.refinedstorage.RSItems;
import com.raoulvdberge.refinedstorage.api.network.node.INetworkNodeProxy;
import com.raoulvdberge.refinedstorage.apiimpl.network.node.diskdrive.NetworkNodeDiskDrive;
import com.melonstudios.createlegacy.block.ModBlocks;
import com.melonstudios.createlegacy.block.kinetic.BlockHandCrank;
import com.melonstudios.createlegacy.tileentity.TileEntityHandCrank;
import net.minecraft.util.EnumFacing;
import mekanism.common.block.states.BlockStateMachine.MachineType;
import mekanism.api.energy.IStrictEnergyStorage;
import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.util.AEPartLocation;
import appeng.me.helpers.MachineSource;
import appeng.tile.storage.TileDrive;
import appeng.util.item.AEItemStack;
import mekanism.common.block.states.BlockStateBasic.BasicBlockType;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.*;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import java.io.File;
import java.util.UUID;

@Mod(modid="qwrepairs", name="Questweft repair tests", version="0.0.1",
        acceptableRemoteVersions="*", dependencies="required-after:questweft")
@Mod.EventBusSubscriber(modid="qwrepairs")
public final class RepairServer {
    static final int ID = 0x654003;
    static int stage = -1, idle;
    static BlockPos pos;
    static final UUID OP = UUID.fromString("11330000-0000-4000-8000-000000000001");
    static final UUID OWNER = UUID.fromString("7bbdb0b1-1967-335b-be5d-3c1a10fe3328");
    static int deliveries, offline;
    static EntityPlayerMP firstPlayer;

    @SubscribeEvent public static void delivery(net.minecraftforge.event.CommandEvent event) {
        if (firstPlayer == null || !"questweft".equals(event.getCommand().getName())
                || !java.util.Arrays.equals(event.getParameters(), new String[]{"deliver", "3", OP.toString()})) return;
        EntityPlayerMP sender = (EntityPlayerMP) event.getSender();
        check(sender.getUniqueID().equals(OWNER) && !sender.canUseCommand(2, "questweft"));
        check(deliveries < 2 ? sender == firstPlayer : deliveries == 2 && offline > 20 && sender != firstPlayer);
        System.out.println("DIAG_WIRE command=" + (++deliveries) + " player=" + OWNER + " operation=" + OP);
    }

    static void verifyPaid(MinecraftServer server, EntityPlayerMP player, QuestData team) throws Exception {
        HandInJournal.Entry receipt = HandIns.journal(server).read(OP);
        check(player.getHeldItemMainhand().getItem() == Items.BREAD
                && player.getHeldItemMainhand().getCount() == 5 && player.experienceTotal == 7
                && team.getTaskData(ServerQuestFile.INSTANCE.getTask(ID + 8)).progress == 3
                && HandIns.journal(server).open().isEmpty()
                && receipt.stage() == HandInJournal.Stage.SETTLED
                && receipt.request().player().equals(OWNER) && receipt.request().amount() == 3);
    }
    static void check(boolean success) {
        if (!success) throw new AssertionError("Repair stage " + stage);
    }
    static void seed(ServerQuestFile file) throws Exception {
        check(file.chapters.isEmpty());
        Chapter chapter = new Chapter(file);
        chapter.id = ID - 2;
        file.chapters.add(chapter);
        Quest quest = new Quest(chapter);
        quest.id = ID - 1;
        chapter.quests.add(quest);
        String[] keys = {"questweft:items", "questweft_create:rpm", "questweft_mekanism:machine_active",
                "questweft_ae2:item_stock", "questweft_refined_storage:disks",
                "questweft_refined_storage:online", "questweft_mekanism:matrix_formed"};
        for (int i = 0; i < keys.length; i++) {
            Task task = TaskType.createTask(quest, keys[i]);
            task.id = ID + i;
            NBTTagCompound nbt = i < 5 ? CompressedStreamTools.read(new File(i + ".nbt")) : new NBTTagCompound();
            if (i >= 5) {
                nbt.setLong("threshold", 1);
                nbt.setInteger("duration", 1200);
            }
            task.readData(nbt);
            quest.tasks.add(task);
        }
        Quest payment = new Quest(chapter);
        chapter.quests.add(payment);
        payment.id = ID + 7;
        Task order = TaskType.createTask(payment, "questweft:hand_in");
        order.id = ID + 8;
        NBTTagCompound config = new NBTTagCompound();
        config.setLong("count", 3);
        config.setString("output", "minecraft:bread");
        order.readData(config);
        payment.tasks.add(order);
        XPReward xp = new XPReward(payment);
        xp.id = ID + 9;
        xp.team = EnumTristate.TRUE;
        xp.xp = 7;
        xp.autoclaim = RewardAutoClaim.ENABLED;
        payment.rewards.add(xp);
        file.refreshIDMap();
        for (QuestData team : file.getAllData()) {
            for (Task task : quest.tasks) team.createTaskData(task);
            team.createTaskData(order);
        }
        file.saveNow();
    }
    static void place(WorldServer world, EntityPlayerMP player, BlockPos p, Block block, int meta) {
        world.setBlockState(p, block.getStateFromMeta(meta));
        block.onBlockPlacedBy(world, p, world.getBlockState(p), player, new ItemStack(block, 1, meta));
    }
    static void matrix(WorldServer world, EntityPlayerMP player, BlockPos p, BasicBlockType type) {
        place(world, player, p, Block.getBlockFromItem(type.getStack(1).getItem()), type.meta);
    }
    @SubscribeEvent public static void run(TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || !new File("repairs").isFile()) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        check(server.isDedicatedServer() && !server.isServerInOnlineMode());
        WorldServer world = server.getWorld(0);
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (file == null) return;
        boolean reader = new File("reader").isFile();
        if (pos == null) {
            pos = world.getSpawnPoint().up(4);
            if (new File("reopen").isFile()) {
                check(file.getTask(ID) != null);
                stage = 13;
            } else if (!reader) seed(file);
            System.out.println("DIAG_READY");
        }
        Bindings state = Bindings.of(server);
        if (new File("finish").isFile()) {
            if (server.getPlayerList().getPlayers().isEmpty() && ++idle > 35) {
                check(state.subscriptions.size() == 0);
                System.out.println("DIAG_IDLE_OK");
                server.initiateShutdown();
            }
            return;
        }
        if (stage == 14 && firstPlayer != null && server.getPlayerList().getPlayers().isEmpty() && ++offline == 21) {
            check(state.subscriptions.size() == 0);
            System.out.println("DIAG_DISCONNECTED players=0 subscriptions=0");
            new File("disconnected").createNewFile();
        }
        BlockPos mill = pos.north(3), crusher = pos.north(6), drive = pos.south(3);
        BlockPos disks = pos.east(5);
        if (stage == 7) ((TileEntityHandCrank)world.getTileEntity(mill.down())).resetTimer();
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            if (player.ticksExisted < 10 || stage >= 0 && stage != 14 && !new File("step-" + stage).isFile()) continue;
            QuestData team = file.getData(player);
            short uid = team.getTeamUID();
            check(uid == (reader ? 32 : 31) && !player.canUseCommand(2,"questweft"));
            BlockPos grid = pos.east(3), casing = pos.west(5);
            // Authoring checks use the actual five FTB quests. Skip the two
            // additional diagnostics and the payment used by the repair suite.
            if (reader && stage == 1) {
                place(world, player, grid.east(), RSBlocks.CONTROLLER, 1);
                stage = 5;
            }
            switch (stage) {
                case -1:
                    world.setBlockState(pos, Blocks.CHEST.getDefaultState());
                    check(state.bind(uid, world.getTileEntity(pos), true));
                    ((TileEntityChest)world.getTileEntity(pos)).setInventorySlotContents(0, new ItemStack(Items.BREAD, 63));
                    break;
                case 0:
                    TileEntityChest chest = (TileEntityChest)world.getTileEntity(pos);
                    chest.setInventorySlotContents(1, new ItemStack(Items.BREAD, 2));
                    break;
                case 1:
                    place(world, player, grid, RSBlocks.STORAGE, 0);
                    check(state.bind(uid, world.getTileEntity(grid), true));
                    break;
                case 2:
                    place(world, player, grid.east(), RSBlocks.CONTROLLER, 1);
                    break;
                case 3:
                    matrix(world, player, casing, BasicBlockType.INDUCTION_CASING);
                    check(state.bind(uid, world.getTileEntity(casing), true));
                    break;
                case 4:
                    for (int x=0; x<4; x++) for (int y=0; y<3; y++) for (int z=0; z<3; z++) {
                        if (x+y+z == 0) continue;
                        BasicBlockType type = BasicBlockType.INDUCTION_CASING;
                        if (y == 1 && z == 1) {
                            if (x == 1) type = BasicBlockType.INDUCTION_CELL;
                            else if (x == 2) type = BasicBlockType.INDUCTION_PROVIDER;
                            else type = BasicBlockType.INDUCTION_PORT;
                        }
                        matrix(world, player, casing.add(x,y,z), type);
                    }
                    break;
                case 5:
                    if (!reader) {
                        if (firstPlayer == null) {
                            check(state.bind(uid, world.getTileEntity(pos), true));
                            check(player.getUniqueID().equals(OWNER) && player.experienceTotal == 0);
                            firstPlayer = player;
                            player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.BREAD, 8));
                            new File("pay-now").createNewFile();
                        }
                        if (deliveries != 2) continue;
                        verifyPaid(server, player, team);
                        System.out.println("DIAG_PAYMENT xp=7 bread=5 progress=3 open=0");
                        new File("paid").createNewFile();
                    }
                    world.setBlockState(mill, ModBlocks.MILLSTONE.getDefaultState());
                    world.setBlockState(mill.down(), ModBlocks.HAND_CRANK.getDefaultState()
                            .withProperty(BlockHandCrank.FACING, EnumFacing.DOWN));
                    check(state.bind(uid, world.getTileEntity(mill), true));
                    break;
                case 6:
                    ((TileEntityHandCrank)world.getTileEntity(mill.down())).resetTimer();
                    break;
                case 7:
                    MachineType machine = MachineType.CRUSHER;
                    place(world, player, crusher, Block.getBlockFromItem(machine.getStack().getItem()), machine.meta);
                    check(state.bind(uid, world.getTileEntity(crusher), true));
                    break;
                case 8:
                    IStrictEnergyStorage power = (IStrictEnergyStorage)world.getTileEntity(crusher);
                    power.setEnergy(power.getMaxEnergy());
                    ((net.minecraft.inventory.IInventory)power).setInventorySlotContents(0, new ItemStack(Blocks.COBBLESTONE, 8));
                    break;
                case 9:
                    appeng.api.definitions.IBlocks blocks = AEApi.instance().definitions().blocks();
                    world.setBlockState(drive.east(), blocks.energyCellCreative().maybeBlock().get().getDefaultState());
                    world.setBlockState(drive, blocks.drive().maybeBlock().get().getDefaultState());
                    TileDrive tile = (TileDrive)world.getTileEntity(drive);
                    check(tile.getInternalInventory().insertItem(0, AEApi.instance().definitions().items()
                            .cell1k().maybeStack(1).get(), false).isEmpty());
                    check(state.bind(uid, tile, true));
                    break;
                case 10:
                    TileDrive network = (TileDrive)world.getTileEntity(drive);
                    IStorageGrid storage = network.getGridNode(AEPartLocation.INTERNAL).getGrid().getCache(IStorageGrid.class);
                    for (int i = 0; i < 3; i++) check(storage.getInventory(AEApi.instance().storage()
                            .getStorageChannel(IItemStorageChannel.class)).injectItems(AEItemStack.fromItemStack(
                                    new ItemStack(Items.IRON_INGOT, 64)), Actionable.MODULATE, new MachineSource(network)) == null);
                    break;
                case 11:
                    place(world, player, disks, RSBlocks.DISK_DRIVE, 0);
                    check(state.bind(uid, world.getTileEntity(disks), true));
                    break;
                case 12:
                    NetworkNodeDiskDrive node = (NetworkNodeDiskDrive)((INetworkNodeProxy<?>)world.getTileEntity(disks)).getNode();
                    for (int slot = 0; slot < 3; slot++) {
                        ItemStack disk = new ItemStack(RSItems.STORAGE_DISK, 1, 1);
                        RSItems.STORAGE_DISK.onUpdate(disk, world, player, slot, false);
                        check(node.getDisks().insertItem(slot, disk, false).isEmpty());
                    }
                    break;
                case 13:
                    if (new File("reopen").isFile()) {
                        String operation = "11330000-0000-4000-8000-000000000001";
                        check(server.getCommandManager().executeCommand(player, "questweft receipts " + operation + " void") == 0);
                        check(server.getCommandManager().executeCommand(player, "questweft deliver 3 " + operation) == 1);
                        check(player.getHeldItemMainhand().getItem() == Items.BREAD
                                && player.getHeldItemMainhand().getCount() == 5 && player.experienceTotal == 7
                                && team.getTaskData(file.getTask(ID+8)).progress == 3
                                && team.getTaskData(file.getTask(ID+4)).progress > 0
                                && HandIns.journal(server).open().isEmpty()
                                && HandIns.journal(server).read(UUID.fromString(operation)).stage() == HandInJournal.Stage.SETTLED);
                        System.out.println("DIAG_REPLAY nonoperator=denied xp=7 bread=5 progress=3 open=0 receipt=SETTLED");
                        new File("paid").createNewFile();
                    }
                    new File("complete").createNewFile();
                    break;
                case 14:
                    if (firstPlayer == null || deliveries != 3) continue;
                    verifyPaid(server, player, team);
                    System.out.println("DIAG_LIVE_REPLAY xp=7 bread=5 progress=3 open=0 receipt=SETTLED");
                    new File("live-replayed").createNewFile();
                    break;
                default: return;
            }
            System.out.println("DIAG_REPAIR " + stage++ + " player=" + player.getUniqueID() + " team=" + uid);
        }
    }
}
