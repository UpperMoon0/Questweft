package dev.nstut.questweft;

import appeng.api.config.Actionable;
import appeng.api.networking.crafting.ICraftingJob;
import appeng.api.parts.IPartHost;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.util.AEPartLocation;
import appeng.parts.automation.ExportBusPart;
import appeng.tile.crafting.CraftingTileEntity;
import appeng.tile.misc.InterfaceTileEntity;
import appeng.tile.storage.DriveTileEntity;
import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.util.Action;
import com.refinedmods.refinedstorage.item.PatternItem;
import com.refinedmods.refinedstorage.tile.CrafterTile;
import com.refinedmods.refinedstorage.tile.ExporterTile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import net.minecraft.block.Block;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.*;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.server.ServerLifecycleHooks;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.Future;

/** Dedicated offline fixture. Distinguish a resumed job from a new order after verified upstream cancellation. */
@Mod.EventBusSubscriber(modid = "questweft")
public final class StorageOrders {
    private static final BlockPos AE = new BlockPos(1605, 106, 1605), RS = AE.below(2), SINK = AE.south().below();
    private static final UUID OWNER = offline("WeftA"), RIVAL = offline("WeftB");
    private static final long STICKS = 0x752005, NUGGETS = 0x752006;
    private static final String MODE = System.getProperty("weft.storage", "");
    private static final String PHASE = System.getProperty("weft.phase", "");
    private static final boolean ae = !MODE.equals("rs"), rs = !MODE.equals("ae2"), resume = PHASE.equals("resume");
    private static final boolean KEEP_TICKET = Boolean.getBoolean("weft.keepTicket");
    private static Future<ICraftingJob> plan;
    private static boolean requested, submitted, checkpoint, opened, done, replaced;
    private static int ticks, loaded, aeUptime, rsUptime, blocked, settled;

    private static UUID offline(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }

    private static void bind(ServerWorld world, Quest quest, TileEntity machine, long id, String provider, String output) {
        check(Bindings.of(world.getServer()).add(OWNER, machine), "Cannot link " + provider);
        Task task = TaskType.createTask(quest, "questweft_" + provider + ":completed_job");
        task.id = id;
        CompoundNBT config = new CompoundNBT();
        config.putLong("count", 10);
        config.putString("scope", "LINKED");
        config.putString("output", "minecraft:" + output);
        task.readData(config);
        task.onCreated();
    }
    static TileEntity block(ServerWorld level, BlockPos pos, String id) {
        Block block = Registry.BLOCK.get(new ResourceLocation(id));
        check(block != net.minecraft.block.Blocks.AIR, "Unknown block " + id);
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        if (id.contains("storage_block"))
            block.setPlacedBy(level, pos, block.defaultBlockState(), null, new ItemStack(block));
        return level.getBlockEntity(pos);
    }
    static ItemStack encode(ServerWorld level, Item in, int count) {
        ItemStack encoded =
                new ItemStack(
                        Registry.ITEM.get(
                                new ResourceLocation("appliedenergistics2:encoded_pattern")));
        ItemStack[] input = new ItemStack[9];
        Arrays.fill(input, ItemStack.EMPTY);
        CraftingInventory inv = new CraftingInventory(new appeng.container.ContainerNull(), 3, 3);
        for (int i = 0; i < count; i++) {
            input[i * 3] = new ItemStack(in);
            inv.setItem(i * 3, input[i * 3]);
        }
        net.minecraft.item.crafting.ICraftingRecipe recipe =
                level.getRecipeManager()
                        .getRecipeFor(net.minecraft.item.crafting.IRecipeType.CRAFTING, inv, level)
                        .get();
        appeng.items.misc.EncodedPatternItem.encodeCraftingPattern(
                encoded, input, new ItemStack[] {recipe.assemble(inv)}, recipe.getId(), false);
        return encoded;
    }
    static ItemStack pattern(Item input) {
        ItemStack stack =
                new ItemStack(Registry.ITEM.get(new ResourceLocation("refinedstorage:pattern")));
        PatternItem.setToCurrentVersion(stack);
        PatternItem.setProcessing(stack, false);
        PatternItem.setInputSlot(stack, 0, new ItemStack(input));
        return stack;
    }

    private static void prepare(ServerWorld world, ServerQuestFile file) {
        check(file.getTask(STICKS) == null && file.getTask(NUGGETS) == null, "Use a fresh save");
        Chapter chapter = new Chapter(file, file.defaultChapterGroup);
        chapter.id = 0x752001;
        chapter.onCreated();
        Quest quest = new Quest(chapter);
        quest.id = 0x752002;
        quest.onCreated();
        IInventory barrel = (IInventory) block(world, SINK, "minecraft:barrel");
        for (int i = 0; i < barrel.getContainerSize(); i++) barrel.setItem(i, new ItemStack(Items.STONE, 64));
        if (ae) {
            block(world, AE, "appliedenergistics2:creative_energy_cell");
            bind(world, quest, block(world, AE.north(), "appliedenergistics2:1k_crafting_storage"), STICKS, "ae2", "stick");
            DriveTileEntity drive = (DriveTileEntity) block(world, AE.west(), "appliedenergistics2:drive");
            check(drive.getInternalInventory().insertItem(0, new ItemStack(Registry.ITEM.get(
                    new ResourceLocation("appliedenergistics2:1k_storage_cell"))), false).isEmpty(), "Cell rejected");
            InterfaceTileEntity provider = (InterfaceTileEntity) block(world, AE.east(), "appliedenergistics2:interface");
            // Leave the assembler disconnected until the checkpoint has been read back.
            // This keeps all input in the CPU rather than in a partially saved craft.
            check(provider.getInventoryByName("patterns").insertItem(0, encode(world, Items.OAK_LOG, 1), false).isEmpty()
                    && provider.getInventoryByName("patterns").insertItem(1, encode(world, Items.OAK_PLANKS, 2), false).isEmpty(),
                    "Patterns rejected");
            IPartHost host = (IPartHost) block(world, AE.south(), "appliedenergistics2:cable_bus");
            appeng.api.definitions.IParts parts = appeng.core.Api.instance().definitions().parts();
            host.addPart(parts.cableGlass().stack(appeng.api.util.AEColor.TRANSPARENT, 1), AEPartLocation.INTERNAL, null, Hand.MAIN_HAND);
            host.addPart(parts.exportBus().stack(1), AEPartLocation.DOWN, null, Hand.MAIN_HAND);
            ExportBusPart bus = (ExportBusPart) host.getPart(AEPartLocation.DOWN);
            ((net.minecraftforge.items.IItemHandlerModifiable) bus.getInventoryByName("config"))
                    .setStackInSlot(0, new ItemStack(Items.STICK));
        }
        if (rs) {
            block(world, RS.west(), "refinedstorage:1k_storage_block");
            block(world, RS, "refinedstorage:creative_controller");
            CrafterTile machine = (CrafterTile) block(world, RS.east(), "refinedstorage:crafter");
            machine.getNode().getPatternInventory().setStackInSlot(0, pattern(Items.IRON_BLOCK));
            machine.getNode().getPatternInventory().setStackInSlot(1, pattern(Items.IRON_INGOT));
            bind(world, quest, machine, NUGGETS, "refined_storage", "iron_nugget");
            world.setBlockAndUpdate(RS.south(), Registry.BLOCK.get(new ResourceLocation("refinedstorage:exporter"))
                    .defaultBlockState().setValue(com.refinedmods.refinedstorage.block.BlockDirection.ANY.getProperty(), Direction.UP));
            ((ExporterTile) world.getBlockEntity(RS.south())).getNode().getItemFilters()
                    .setStackInSlot(0, new ItemStack(Items.IRON_NUGGET));
        }
        file.refreshIDMap();
        file.save();
    }

    private static int count(IInventory inv, Item item) {
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++)
            if (inv.getItem(i).getItem() == item) total += inv.getItem(i).getCount();
        return total;
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (done || event.phase != TickEvent.Phase.END || !MODE.matches("ae2|rs|both")
                || !PHASE.matches("control|clean|crash|resume")) return;
        if (ticks == 0 && !Files.isRegularFile(Paths.get("disposable-storage"))) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ServerWorld world = server.overworld();
        check(server.isDedicatedServer() && !server.usesAuthentication() && server.getPlayerCount() == 0, "Offline dedicated only");
        check(++ticks < 3000, "Storage timeout");
        if (ticks < 20) return;
        if (ticks == 20) {
            if (!resume || !KEEP_TICKET) {
                check(world.getChunkSource().getChunkNow(100, 100) == null, "Expected unloaded target");
                System.out.println("WEFT_UNLOADED " + PHASE);
            } else {
                check(world.getForcedChunks().contains(new ChunkPos(AE).toLong()), "Missing saved ticket");
                System.out.println("WEFT_TICKET " + PHASE);
            }
            world.setChunkForced(100, 100, true);
            return;
        }
        if (!world.getChunkSource().isEntityTickingChunk(new ChunkPos(AE))) return;
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        TeamData owner = file.getData(OWNER), rival = file.getData(RIVAL);
        if (++loaded == 1 && !resume) prepare(world, file);
        CraftingTileEntity cpu = ae ? (CraftingTileEntity) world.getBlockEntity(AE.north()) : null;
        CrafterTile machine = rs ? (CrafterTile) world.getBlockEntity(RS.east()) : null;
        INetwork net = rs ? machine.getNode().getNetwork() : null;
        aeUptime = ae && cpu.getCluster() != null && cpu.getCluster().isActive() ? aeUptime + 1 : 0;
        rsUptime = rs && net != null && machine.getNode().isActive() && net.canRun() ? rsUptime + 1 : 0;
        if ((ae && aeUptime == 0) || (rs && rsUptime == 0) || (!resume && loaded < 100)) return;
        IItemStorageChannel channel = appeng.core.Api.instance().storage().getStorageChannel(IItemStorageChannel.class);
        IMEMonitor<IAEItemStack> store = ae ? cpu.getProxy().getStorage().getInventory(channel) : null;
        if (!resume && !submitted) {
            if (ae) {
                if (plan == null) {
                    check(store.injectItems(channel.createStack(new ItemStack(Items.OAK_LOG, 8)), Actionable.MODULATE,
                            cpu.getCluster().getActionSource()) == null, "AE2 input rejected");
                    plan = cpu.getProxy().getCrafting().beginCraftingJob(world, cpu.getProxy().getGrid(),
                            cpu.getCluster().getActionSource(), channel.createStack(new ItemStack(Items.STICK, 64)), null);
                }
                if (!plan.isDone()) return;
            }
            if (rs && !requested) {
                requested = true;
                check(net.insertItem(new ItemStack(Items.IRON_BLOCK), 1, Action.PERFORM).isEmpty(), "RS input rejected");
                check(net.getCraftingManager().request(machine, new ItemStack(Items.IRON_NUGGET), 81) != null, "RS order rejected");
                machine.setChanged();
            }
            // Delay CPU submission until the asynchronous RS order actually exists.
            // The checkpoint now precedes dispatch to the molecular assembler.
            if (rs && net.getCraftingManager().getTasks().isEmpty()) return;
            if (ae) {
                check(!plan.get().isSimulation() && cpu.getProxy().getCrafting().submitJob(plan.get(), null,
                        cpu.getCluster(), true, cpu.getCluster().getActionSource()) != null, "AE2 order rejected");
                cpu.setChanged();
            }
            submitted = true;
        }
        boolean aeBusy = ae && cpu.getCluster().isBusy(), rsBusy = rs && !net.getCraftingManager().getTasks().isEmpty();
        if (!checkpoint && !resume && ((ae && !aeBusy) || (rs && !rsBusy))) return;
        IInventory barrel = (IInventory) world.getBlockEntity(SINK);
        IAEItemStack stored = ae ? store.extractItems(channel.createStack(new ItemStack(Items.STICK, 128)), Actionable.SIMULATE,
                cpu.getCluster().getActionSource()) : null;
        int sticks = count(barrel, Items.STICK), nuggets = count(barrel, Items.IRON_NUGGET);
        long totalAE = sticks + (stored == null ? 0 : stored.getStackSize());
        int totalRS = nuggets + (rs ? net.extractItem(new ItemStack(Items.IRON_NUGGET), 256, Action.SIMULATE).getCount() : 0);
        long x = ae ? owner.getProgress(file.getTask(STICKS)) : 0;
        long y = rs ? owner.getProgress(file.getTask(NUGGETS)) : 0;
        long other = (ae ? rival.getProgress(file.getTask(STICKS)) : 0) + (rs ? rival.getProgress(file.getTask(NUGGETS)) : 0);
        String ledger = String.format(java.util.Locale.ROOT,
                "{\"mode\":\"%s\",\"aeBusy\":%b,\"rsBusy\":%b,\"sticks\":%d,\"nuggets\":%d,\"aeCredit\":%d,\"rsCredit\":%d,"
                        + "\"rival\":%d,\"aeUptime\":%d,\"rsUptime\":%d,\"deliveredAE\":%d,\"deliveredRS\":%d,\"tick\":%d}",
                MODE, aeBusy, rsBusy, totalAE, totalRS, x, y, other, aeUptime, rsUptime, sticks, nuggets, ticks);
        check(totalAE <= (ae ? 64 : 0) && totalRS <= (rs ? 81 : 0) && other == 0, "Duplicate output or rival credit " + ledger);
        check(x <= 1 && y <= 1 && (!aeBusy || x == 0) && (!rsBusy || y == 0), "Premature order credit " + ledger);
        if (!checkpoint) {
            checkpoint = true;
            if (resume) {
                System.out.println("WEFT_STORAGE resume " + ledger);
            } else {
                check(x + y == 0, "Credited at submission");
                if (!KEEP_TICKET && !PHASE.equals("control")) world.setChunkForced(100, 100, false);
                if (ae) {
                    CompoundNBT pending = new CompoundNBT();
                    cpu.getCluster().writeToNBT(pending);
                    System.out.println("WEFT_CHECKPOINT " + pending);
                }
                file.saveNow();
                server.saveAllChunks(true, true, true);
                System.out.println("WEFT_STORAGE before " + ledger);
                System.out.flush();
                if (PHASE.equals("crash")) Runtime.getRuntime().halt(73);
                if (PHASE.equals("clean")) {
                    done = true;
                    server.halt(false);
                }
                return;
            }
        }
        if (ae && world.isEmptyBlock(AE.east(2))) {
            CompoundNBT pending = new CompoundNBT();
            cpu.getCluster().writeToNBT(pending);
            System.out.println("WEFT_RECONNECT " + pending);
            block(world, AE.east(2), "appliedenergistics2:molecular_assembler");
        }
        if (ticks % 100 == 0) System.out.println("WEFT_POLL " + ledger);
        // Simulate an operator cancelling a stalled CPU on the isolated test network.
        // No production path retries or cancels orders.
        if (resume && ae && !replaced && aeUptime == 600 && aeBusy && totalAE == 0 && x == 0) {
            System.out.println("WEFT_STORAGE stalled " + ledger);
            CompoundNBT snapshot = new CompoundNBT();
            cpu.getCluster().writeToNBT(snapshot);
            System.out.println("WEFT_CPU " + snapshot);
            cpu.getCluster().cancel();
            return;
        }
        // AE2 8.4.7 may cancel a standalone CPU job when the grid disconnects.
        // Never retry on a timer alone. Require the full original input back in the
        // previously empty cell, no output, an idle CPU and no quest credit.
        if (resume && ae && !replaced && aeUptime >= 200 && !aeBusy && totalAE == 0 && x == 0) {
            IAEItemStack returned = store.extractItems(channel.createStack(new ItemStack(Items.OAK_LOG, 64)),
                    Actionable.SIMULATE, cpu.getCluster().getActionSource());
            if (aeUptime == 200 || aeUptime == 601) System.out.println("WEFT_IDLE availableLogs=" + (returned == null ? 0 : returned.getStackSize()));
            if (returned != null && returned.getStackSize() == 8) {
                if (plan == null) {
                    System.out.println("WEFT_STORAGE cancelled " + ledger);
                    plan = cpu.getProxy().getCrafting().beginCraftingJob(world, cpu.getProxy().getGrid(),
                            cpu.getCluster().getActionSource(), channel.createStack(new ItemStack(Items.STICK, 64)), null);
                }
                if (!plan.isDone()) return;
                check(!plan.get().isSimulation() && cpu.getProxy().getCrafting().submitJob(plan.get(), null,
                        cpu.getCluster(), true, cpu.getCluster().getActionSource()) != null, "AE2 retry rejected");
                replaced = true;
                System.out.println("WEFT_RETRY originalLogs=8 newInputs=0");
                return;
            }
        }
        if (!opened) {
            check(count(barrel, Items.STONE) == barrel.getContainerSize() * 64, "Lost blocker");
            if (aeBusy || rsBusy || totalAE != (ae ? 64 : 0) || totalRS != (rs ? 81 : 0)) {
                if (loaded > 1600 && !aeBusy && !rsBusy) throw new AssertionError("Upstream orders absent " + ledger);
                return;
            }
            check(x == (ae ? 1 : 0) && y == (rs ? 1 : 0), "Missing completed job " + ledger);
            if (++blocked < 40) return;
            System.out.println("WEFT_STORAGE blocked " + ledger);
            barrel.clearContent();
            barrel.setChanged();
            opened = true;
        } else if (sticks == (ae ? 64 : 0) && nuggets == (rs ? 81 : 0)) {
            if (++settled < 40) return;
            check(x == (ae ? 1 : 0) && y == (rs ? 1 : 0), "Unexpected final credits " + ledger);
            world.setChunkForced(100, 100, false);
            file.saveNow();
            server.saveAllChunks(true, true, true);
            System.out.println("WEFT_STORAGE finish " + ledger);
            done = true;
            server.halt(false);
        } else {
            // Multiple native exporter cycles per tick after the physical obstruction clears.
            if (ae) {
                ExportBusPart bus = (ExportBusPart) ((IPartHost) world.getBlockEntity(AE.south())).getPart(AEPartLocation.DOWN);
                for (int i = 0; i < 4; i++) bus.tickingRequest(bus.getGridNode(), 10);
            }
            if (rs) for (int i = 0; i < 16; i++) ((ExporterTile) world.getBlockEntity(RS.south())).getNode().update();
        }
    }
}
