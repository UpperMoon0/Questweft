package example;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.nstut.questweft.api.Processing;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.UUID;
import java.nio.file.*;

@EventBusSubscriber(modid = "weftworkshop")
public final class Check {
    private static final BlockPos POS = new BlockPos(5, 100, 5);
    private static int tick;
    private static java.util.function.BiConsumer<BlockEntity, ItemStack> handler;

    public static void whenTransferred(java.util.function.BiConsumer<BlockEntity, ItemStack> callback) {
        handler = callback;
    }

    public record Commit(BlockEntity machine, ItemStack input, ItemStack[] results, ItemStack surrendered,
                         int water, int supplied, int useful) {}
    private static java.util.function.Consumer<Commit> recipe;
    public static void whenProcessed(java.util.function.Consumer<Commit> callback) { recipe = callback; }

    private static void process(ServerQuestFile file, BarrelBlockEntity source, BarrelBlockEntity destination) {
        require(recipe != null, "Missing recipe callback");
        // Test-only saw. Commit one log and a water bucket, two result stacks and a final delivery.
        source.setItem(1, new ItemStack(Items.OAK_LOG));
        source.setItem(2, new ItemStack(Items.WATER_BUCKET));
        var log = source.removeItem(1, 1);
        require(log.is(Items.OAK_LOG) && source.removeItem(2, 1).is(Items.WATER_BUCKET), "Input");
        source.setItem(2, new ItemStack(Items.BUCKET));
        for (int i = 3; i < 5; i++) source.setItem(i, new ItemStack(Items.OAK_PLANKS, 2));
        var paid = destination.removeItem(0, 2);
        require(paid.is(Items.BREAD) && paid.getCount() == 2 && destination.getItem(0).isEmpty(), "Delivery");
        var outputs = new ItemStack[]{source.getItem(3).copy(), source.getItem(4).copy()};
        recipe.accept(new Commit(source, log, outputs, paid, 1000, 100, 80));
        int[] values = {4,1000,100,100,8000,2};
        for (int i = 0; i < values.length; i++) {
            var task = file.getTask(0x51AD008L + i);
            System.out.println("WORKSHOP_CALLBACK " + i + " owner=" + owner.getProgress(task) + " rival=" + other.getProgress(task));
            require(owner.getProgress(task) == values[i] && other.getProgress(task) == 0, "Script result " + i);
        }
    }

    private static TeamData owner, other;
    private static FakePlayer player;
    private static void require(boolean ok, String why) { if (!ok) throw new AssertionError(why); }

    @SubscribeEvent public static void run(ServerTickEvent.Post event) throws Exception {
        var server = event.getServer();
        if (!Files.exists(Path.of("disposable-workshop")) || !server.isDedicatedServer() || server.usesAuthentication()) return;
        var level = server.overworld();
        var file = ServerQuestFile.getInstance();
        if (++tick == 1) level.setChunkForced(0, 0, true);
        if (tick < 25 || tick > 280) return;
        if (tick == 25) {
            var manager = dev.ftb.mods.ftbteams.data.TeamManagerImpl.INSTANCE;
            for (String name : java.util.List.of("Observer", "Artisan")) {
                var uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                player = new FakePlayer(level, new GameProfile(uuid, name));
                manager.playerLoggedIn(null, uuid, name);
                other = owner;
                owner = file.getTeamData(player).orElseThrow();
            }
            manager.saveNow();
            for (int i = 1; i <= 6; i++) require(file.getTask(0x51AD000L+i) != null, "Missing imported task " + i);
            if (Boolean.getBoolean("workshop.check")) {
                verify(file);
                var transfer = file.getTask(0x51AD007L);
                require(handler != null && owner.getProgress(transfer) == 0, "Expected script with no prior transfer");
                var source = (BarrelBlockEntity) level.getBlockEntity(POS);
                level.setBlockAndUpdate(POS.west(), Blocks.BARREL.defaultBlockState());
                var target = (BarrelBlockEntity) level.getBlockEntity(POS.west());
                require(target.getItem(0).isEmpty() && source.getItem(0).is(Items.BREAD)
                        && source.getItem(0).getCount() == 4, "Expected empty destination and four bread");
                var moved = source.removeItem(0, 2);
                target.setItem(0, moved.copy());
                require(source.getItem(0).getCount() == 2 && ItemStack.matches(target.getItem(0), moved), "Transfer failed");
                handler.accept(source, moved);
                require(owner.getProgress(transfer) == 2 && other.getProgress(transfer) == 0, "Incorrect script credit");
                System.out.println("WORKSHOP_TRANSFER source=2 target=2 owner=2 rival=0 callbacks=2");
                process(file, source, target);
                server.halt(false);
                tick = 281;
                return;
            }
            for (int i = 8; i <= 13; i++) require(recipe == null && owner.getProgress(file.getTask(0x51AD000L+i)) == 0, "Unscripted progress");
            require(handler == null && owner.getProgress(file.getTask(0x51AD007L)) == 0, "Unexpected script");
            level.setBlockAndUpdate(POS, Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(POS.east(), Blocks.FURNACE.defaultBlockState());
            var barrel = (BarrelBlockEntity) level.getBlockEntity(POS);
            var furnace = (FurnaceBlockEntity) level.getBlockEntity(POS.east());
            // Test fixture alone emulates operator binding. Provider code uses the public API exclusively.
            var type = Class.forName("dev.nstut.questweft.Bindings");
            var of = type.getDeclaredMethod("of", net.minecraft.server.MinecraftServer.class);
            of.setAccessible(true);
            Object bindings = of.invoke(null, server);
            for (String method : java.util.List.of("bind","add")) {
                var link = type.getDeclaredMethod(method, UUID.class, BlockEntity.class);
                link.setAccessible(true);
                require((boolean) link.invoke(bindings, owner.getTeamId(), method.equals("bind") ? barrel : furnace), "Link failed");
            }
            barrel.setItem(0, new ItemStack(Items.BREAD, 4));
            furnace.setItem(0, new ItemStack(Items.RAW_IRON));
            furnace.setItem(1, new ItemStack(Items.COAL));
            var offer = new ItemStack(Items.BREAD, 2);
            var payment = UUID.nameUUIDFromBytes("workshop".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            require(Processing.surrender(barrel, "questweft:hand_in", payment, offer.copy(), () -> {
                offer.shrink(2);
                return true;
            }) && offer.isEmpty(), "No payment");
        }
        for (int i : new int[]{1, 2, 5, 6}) file.getTask(0x51AD000L+i).submitTask(owner, player, ItemStack.EMPTY);
        if (tick == 280) {
            require(((FurnaceBlockEntity) level.getBlockEntity(POS.east())).getItem(2).is(Items.IRON_INGOT), "Physical output");
            verify(file);
            level.setChunkForced(0,0,false);
            server.halt(false);
        }
    }

    private static void verify(ServerQuestFile file) {
        for (int i = 1; i <= 6; i++) {
            var task = file.getTask(0x51AD000L+i);
            System.out.println("WORKSHOP " + i + " owner=" + owner.getProgress(task) + " rival=" + other.getProgress(task));
            require(owner.isCompleted(task) && other.getProgress(task) == 0, "Task " + i);
        }
        System.out.println("WORKSHOP_PASS restart=" + Boolean.getBoolean("workshop.check"));
    }
}
