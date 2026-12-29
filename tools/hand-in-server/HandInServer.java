package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.mixin.PlayerSave;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

/** Disposable server only. Never include this subscriber in distributed artifacts. */
@EventBusSubscriber(modid = "questweft")
public final class HandInServer {
    private static final String STEP = System.getProperty("handIn.step", "");
    private static final String PHASE = System.getProperty("handIn.phase", "");
    private static final UUID OP = id("receipt-" + STEP);
    private static final long TASK = 0x751003L;
    private static boolean ran, armed;
    private static Path receipt;

    private static UUID id(String key) { return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)); }
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
    private static void interrupt(String where) {
        if (armed && STEP.equals(where)) {
            System.out.println("HAND_IN_HALT " + where + " operation=" + OP);
            System.out.flush();
            Runtime.getRuntime().halt(71);
        }
    }

    private static final class Payer extends FakePlayer {
        Payer(ServerLevel level, String name) { super(level, new GameProfile(id("OfflinePlayer:" + name), name)); }

        @Override public CompoundTag getPersistentData() {
            if (armed && Files.exists(receipt)) interrupt("before");
            return super.getPersistentData();
        }

        @Override public void giveExperiencePoints(int points) {
            super.giveExperiencePoints(points);
            interrupt("xp");
        }
    }

    @SubscribeEvent public static void saved(PlayerEvent.SaveToFile event) {
        if (event.getEntity() instanceof Payer) interrupt("removed");
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (ran || STEP.isEmpty() || !Files.isRegularFile(Path.of("disposable-hand-in-world"))) return;
        ran = true;
        try {
            run(event.getServer());
            System.out.println("HAND_IN_PASS " + STEP + " " + PHASE);
            event.getServer().halt(false);
        } catch (Throwable e) {
            e.printStackTrace();
            Runtime.getRuntime().halt(72);
        }
    }

    private static void run(MinecraftServer server) throws Exception {
        check(server.isDedicatedServer() && !server.usesAuthentication(), "Dedicated offline worlds only");
        var level = server.overworld();
        var file = ServerQuestFile.INSTANCE;
        var payer = new Payer(level, "WeftA");
        var other = new Payer(level, "WeftB");
        var team = file.getOrCreateTeamData(payer.getUUID());
        var rival = file.getOrCreateTeamData(other.getUUID());
        var task = (ProcessingTask) file.getTask(TASK);
        if (task == null) {
            var chapter = new Chapter(0x751001, file, file.getDefaultChapterGroup());
            chapter.onCreated();
            var quest = new Quest(0x751002, chapter);
            quest.onCreated();
            task = (ProcessingTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:personal_hand_in")).createTask(TASK, quest);
            var config = new CompoundTag();
            config.putLong("count", 3);
            config.putString("output", "minecraft:bread");
            config.putInt("personal_xp", 7);
            task.readData(config, level.registryAccess());
            task.onCreated();
        }
        var pos = new BlockPos(0, 100, 0);
        level.getChunkAt(pos);
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        check(Bindings.of(server).bind(team.getTeamId(), level.getBlockEntity(pos)), "Link failed");
        var journal = HandIns.journal(server);
        receipt = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("questweft/hand-ins/" + OP + ".receipt");
        if (PHASE.equals("crash")) {
            payer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 8));
            ((PlayerSave) server.getPlayerList()).questweft$save(payer);
            team.markDirty();
            file.saveNow();
            server.saveEverything(true, true, true);
            snapshot(payer, task, team, 8, 0, 0, 0);
            armed = true;
            check(task.payPersonal(team, server, payer, 3, OP), "Initial payment rejected");
            interrupt("credited");
            throw new AssertionError("Missed interruption");
        }

        check(server.getPlayerList().load(payer).isPresent(), "Missing payer snapshot");
        var entry = journal.read(OP);
        check(entry != null && payer.getUUID().equals(entry.request().player()) && entry.request().team().equals(team.getTeamId()),
                "Receipt identity");
        System.out.println("HAND_IN_RECEIPT " + entry);
        if (PHASE.equals("recover")) {
            boolean debit = STEP.equals("removed") || STEP.equals("credited");
            snapshot(payer, task, team, debit ? 5 : 8, debit ? 3 : 0, STEP.equals("credited") ? 3 : 0, debit ? 7 : 0);
            check(!journal.resolve(OP, false, true), "Unauthorized resolution");
            check(HandIns.resume(server, other, rival, OP), "Rival replay");
            check(HandIns.resume(server, payer, team, OP), "Recovery failed");
            if (!debit) {
                snapshot(payer, task, team, 8, 0, 0, 0);
                check(!task.payPersonal(team, server, payer, 3, id("unsafe-retry")), "Conflict allowed");
                // Test operator verifies baseline balances and voids the undebited request.
                check(journal.resolve(OP, true, false), "Void refused");
                check(task.payPersonal(team, server, payer, 3, id("fresh")), "New payment failed");
            }
        }
        check(HandIns.resume(server, payer, team, OP), "Repeated recovery lost receipt");
        check(!journal.resolve(OP, true, false), "Second resolution succeeded");
        check(!task.payPersonal(team, server, payer, 3, OP), "Paid twice");
        snapshot(payer, task, team, 5, 3, 3, 7);
        check(rival.getProgress(task) == 0 && other.totalExperience == 0, "Rival credit");
        check(journal.open().isEmpty(), "Unexpected unresolved operations");
    }

    private static void snapshot(Payer player, ProcessingTask task, TeamData team, int held, int personal, int shared, int xp) {
        String actual = player.getMainHandItem().getCount() + "/" + task.personalProgress(player)
                + "/" + team.getProgress(task) + "/" + player.totalExperience;
        String expected = held + "/" + personal + "/" + shared + "/" + xp;
        System.out.println("HAND_IN_LEDGER " + STEP + " " + PHASE + " held/personal/team/xp expected=" + expected + " actual=" + actual);
        check(actual.equals(expected), "Ledger discrepancy");
    }
}
