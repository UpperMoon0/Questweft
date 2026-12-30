package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.util.NBTUtils;
import com.feed_the_beast.ftbquests.quest.ServerQuestFile;
import com.feed_the_beast.ftbquests.quest.task.TaskData;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import com.feed_the_beast.ftbquests.util.ServerQuestData;
import com.mojang.authlib.GameProfile;
import dev.nstut.questweft.api.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.*;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;

@Mod(modid="relayprobe", version="0.0.1", dependencies="required-after:questweft")
@Mod.EventBusSubscriber(modid="relayprobe")
public final class Relay {
    static boolean enabled, reload;
    static final BlockPos LOCAL = new BlockPos(4,99,4), REMOTE = new BlockPos(1601,99,1);
    static final short ALPHA = 31, RIVAL = 32;
    static TileEntityChest remote;
    static TileEntity left, right;
    static int tick, reads, north, south;
    static FakePlayer baker;
    static ServerQuestData team, rival;
    static Bindings links;

    @Mod.EventHandler public void setup(FMLServerAboutToStartEvent event) {
        MinecraftServer server = event.getServer();
        if (!new File("disposable-relay").isFile() || !server.isDedicatedServer()
                || server.isServerInOnlineMode() || !"world".equals(server.getFolderName())) return;
        reload = new File("world/level.dat").exists();
        if (!reload) {
            seed("alpha", ALPHA, "WeftA");
            seed("rival", RIVAL, "WeftB");
        }
        StockIdentity.register(TileEntityNote.class, (tile, view) -> view instanceof View ? ((View)view).getInv() : view);
        enabled = true;
    }

    @SubscribeEvent public static void register(RegistryEvent.Register<TaskType> event) {
        Metrics.register(event, "relayprobe:count", "minecraft:items/bread",
                (tile, filter) -> tile instanceof TileEntityNote && remote != null ? 6 : -1, tile -> remote);
    }

    static class View extends InvWrapper {
        View(TileEntityChest target) { super(target); }
        @Override public ItemStack getStackInSlot(int slot) {
            reads++;
            return super.getStackInSlot(slot);
        }
    }

    @SubscribeEvent public static void attach(AttachCapabilitiesEvent<TileEntity> event) {
        if (!enabled || !(event.getObject() instanceof TileEntityNote)) return;
        event.addCapability(new ResourceLocation("relayprobe:forward"), new ICapabilityProvider() {
            @Override public boolean hasCapability(Capability<?> cap, EnumFacing side) {
                return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && remote != null;
            }
            @Override public <T> T getCapability(Capability<T> cap, EnumFacing side) {
                if (!hasCapability(cap, side)) return null;
                if (side == EnumFacing.NORTH) north++;
                if (side == EnumFacing.SOUTH) south++;
                return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(new View(remote));
            }
        });
    }

    private static UUID id(String key) {
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }
    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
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
    static TaskData<?> data(ServerQuestData owner, int i) {
        return owner.getTaskData(ServerQuestFile.INSTANCE.getTask(0x7c1200 + i));
    }

    static void sample(String phase, int expected) {
        reads = north = south = 0;
        for (int i=1; i<=3; i++) data(team,i).submitTask(baker, ItemStack.EMPTY);
        long linked = data(team,1).progress, single = data(team,2).progress, custom = data(team,3).progress;
        System.out.println("RELAY " + phase + " linked=" + linked + " single=" + single + " provider=" + custom
                + " slotReads=" + reads + " north=" + north + " south=" + south);
        check(linked == expected && single == expected && custom == expected, "ownership " + phase);
        check(expected == 0 ? reads == 0 : reads == 81 && north == 2 && south == 1, "unexpected stock reads " + phase);
    }

    static void powerAndDelivery() {
        EnergyStorage store = new EnergyStorage(1000);
        Object generation = new Object();
        int generated = store.receiveEnergy(240, false);
        ResourceEvents.generated(left, generation, generated);
        ResourceEvents.generated(right, generation, generated);
        int supplied = store.extractEnergy(120, false);
        EnergyStorage sink = new EnergyStorage(90);
        int useful = sink.receiveEnergy(supplied, false);
        Object conversion = new Object();
        ResourceEvents.consumed(left, conversion, supplied);
        ResourceEvents.converted(left, conversion, useful, supplied);
        ResourceEvents.converted(right, conversion, useful, supplied);
        ItemStack paid = remote.decrStackSize(0, 2);
        Object receipt = new Object();
        ResourceEvents.delivered(right, receipt, paid);
        ResourceEvents.delivered(left, receipt, paid);
        check(remote.getStackInSlot(0).getCount() == 4 && store.getEnergyStored() == 120
                && sink.getEnergyStored() == 90, "physical amounts");
    }

    static void audit() {
        long[] expected = {240,120,7500,2,0,0};
        for (int i=0; i<expected.length; i++) {
            check(data(team,4+i).progress == expected[i], "evidence " + i + " got " + data(team,4+i).progress);
            check(data(rival,4+i).progress == 0, "rival " + i);
        }
        System.out.println("RELAY generated=240 consumed=120 basisPoints=7500 delivered=2 produced=0 moved=0 rival=0");
    }

    static void install(MinecraftServer server, WorldServer world) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        team = file.getData("alpha");
        rival = file.getData("rival");
        baker = new FakePlayer(world, new GameProfile(id("OfflinePlayer:WeftA"), "WeftA"));
        check(team != null && rival != null && file.getData(baker) == team, "teams");
        links = Bindings.of(server);
        world.getChunk(LOCAL);
        world.getChunk(REMOTE);
        if (!reload) {
            world.setBlockState(LOCAL, Blocks.NOTEBLOCK.getDefaultState());
            world.setBlockState(LOCAL.east(2), Blocks.NOTEBLOCK.getDefaultState());
            world.setBlockState(REMOTE, Blocks.CHEST.getDefaultState());
        }
        left = world.getTileEntity(LOCAL);
        right = world.getTileEntity(LOCAL.east(2));
        remote = (TileEntityChest)world.getTileEntity(REMOTE);
        if (!reload) {
            remote.setInventorySlotContents(0, new ItemStack(Items.BREAD, 6));
            check(links.bind(ALPHA, left, true) && links.bind(ALPHA, right, false) && links.bind(ALPHA, remote, false), "links");
            check(!links.bind(ALPHA, right, false) && !links.bind(RIVAL, remote, false), "duplicate");
        }
    }

    @SubscribeEvent public static void run(TickEvent.ServerTickEvent event) {
        if (!enabled || event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = server.getWorld(0);
        try {
            if (++tick == 1) install(server, world);
            if (reload) {
                check(remote.getStackInSlot(0).getCount() == 4 && links.all(ALPHA).size() == 3, "reset on reload");
            } else switch (tick) {
                case 1: sample("shared",6); return;
                case 2:
                    links.release(0, REMOTE);
                    check(links.bind(RIVAL, remote, true), "transfer");
                    sample("rival",0); return;
                case 3:
                    links.unbind(RIVAL);
                    sample("unowned",0); return;
                case 4:
                    check(links.bind(ALPHA, remote, false), "rebind");
                    sample("relinked",6); return;
                case 5:
                    world.setBlockState(REMOTE, Blocks.TRAPPED_CHEST.getDefaultState());
                    remote = (TileEntityChest)world.getTileEntity(REMOTE);
                    remote.setInventorySlotContents(0, new ItemStack(Items.BREAD, 6));
                    sample("changed-block",0); return;
                case 6:
                    links.release(0, REMOTE);
                    check(links.bind(ALPHA, remote, false), "bind replacement");
                    sample("replacement",6);
                    world.getChunkProvider().queueUnload(world.getChunk(REMOTE));
                    return;
                case 7: case 8: case 9: return;
                case 10:
                    check(!world.isBlockLoaded(REMOTE, false), "unload");
                    sample("detached",0);
                    check(!world.isBlockLoaded(REMOTE, false), "forced load");
                    return;
                default:
                    world.getChunk(REMOTE);
                    TileEntityChest current = (TileEntityChest)world.getTileEntity(REMOTE);
                    check(current != remote, "old tile retained");
                    remote = current;
                    sample("reloaded",6);
                    powerAndDelivery();
            }
            audit();
            System.out.println("RELAY PASS " + (reload ? "reload" : "play"));
            enabled = false;
            server.initiateShutdown();
        } catch (Throwable failure) {
            failure.printStackTrace();
            FMLCommonHandler.instance().exitJava(73,true);
        }
    }
}
