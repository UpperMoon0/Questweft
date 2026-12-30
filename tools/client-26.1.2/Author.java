package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

import static dev.nstut.questweft.Loopback.*;

final class Author {
    static final boolean OBSERVER = MODE.equals("observer");
    static final long ID = 0x721001;
    static final String[] METRICS = {"questweft:items", "questweft:infrastructure",
            "questweft_refined_storage:online", "questweft_refined_storage:disk_percent"};
    static Path preview(int i) { return ROOT.resolve("previews").resolve("objective-" + i); }
    static MeasurementTask find(Chapter chapter, int i) {
        var type = TaskTypes.TYPES.get(Identifier.parse(METRICS[i]));
        return (MeasurementTask) chapter.getQuests().stream().flatMap(q -> q.getTasks().stream())
                .filter(t -> t.getType() == type).findFirst().orElseThrow();
    }
    static void setup(ServerLevel level) {
        var file = ServerQuestFile.getInstance();
        if (!OBSERVER) new Chapter(ID, file, file.getDefaultChapterGroup()).onCreated();
        var chapter = file.getChapter(ID);
        if (chapter == null || chapter.getQuests().size() != (OBSERVER ? METRICS.length : 0))
            throw new AssertionError("Saved chapter mismatch");
        file.markDirty();
    }

    int phase = -1, ticks;
    void tick(GameTestHelper test, Loopback run) throws IOException {
        var server = run.level.getServer();
        var players = server.getPlayerList();
        String name = OBSERVER ? "WeftB" : "WeftA";
        var player = players.getPlayerByName(name);
        if (player == null || !Files.exists(ROOT.resolve("joined"))) return;
        var file = ServerQuestFile.getInstance();
        var team = file.getTeamData(player).orElseThrow();
        var account = new net.minecraft.server.players.NameAndId(player.getGameProfile());
        test.assertTrue(player.getUUID().equals(UUID.nameUUIDFromBytes(("OfflinePlayer:" + name)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8))), "Wrong offline UUID");
        var chapter = file.getChapter(ID);
        if (!OBSERVER && phase < 0) {
            players.op(account, Optional.of(net.minecraft.server.permissions.LevelBasedPermissionSet.GAMEMASTER), Optional.of(false));
            team.setPlayerEditMode(player, true);
            System.out.println("EDIT_PERMISSION " + player.permissions() + " editing=" + team.isPlayerInEditMode(player));
            PacketDistributor.sendToPlayer(player, new dev.ftb.mods.ftbquests.net.SyncEditingModeMessage(player.getUUID(), true));
            test.assertTrue(dev.ftb.mods.ftbquests.integration.PermissionsHelper.canPlayerEdit(player), "No server editing permission");
            PacketDistributor.sendToPlayer(player, new dev.ftb.mods.ftbquests.net.SyncEditorPermissionMessage(true));
            Files.createFile(ROOT.resolve("editor"));
            phase++;
        }
        if (!Files.exists(ROOT.resolve("synced"))) return;
        if (!OBSERVER) {
            test.assertTrue(chapter.getQuests().size() == METRICS.length, "Missing objectives");
            var positions = new HashSet<String>();
            for (int i = 0; i < METRICS.length; i++) {
                var task = find(chapter, i);
                var q = task.getQuest();
                test.assertTrue(positions.add(q.getX() + "," + q.getY()), "Overlapping objectives");
                System.out.println("EDIT_SAVED " + i + " " + q.getX() + "," + q.getY() + " task=" + task.id);
            }
            file.markDirty();
            file.saveNow();
            System.out.println("CLIENT26_PASS saved=" + chapter.getQuests().size());
            test.succeed();
            return;
        }
        test.assertTrue(!players.isOp(account), "Reader must be non-op");
        if (phase < 0 || Files.exists(ROOT.resolve("seen-" + phase))) {
            if (++phase == 8) {
                links(player, run.level, name, run.pos);
                System.out.println("CLIENT26_PASS non-op=" + player.getUUID());
                test.succeed();
                return;
            }
            var pos = run.pos.above(3 * (phase / 2));
            var id = team.getTeamId();
            switch (phase) {
                case 0, 1 -> run.stock(id, pos, phase == 0 ? 32 : 34);
                case 2, 3 -> {
                    run.level.setBlockAndUpdate(pos, (phase == 2 ? Blocks.CHEST : Blocks.BARREL).defaultBlockState());
                    run.link(id, pos);
                }
                case 4, 5 -> {
                    if (phase == 4) run.place(pos, "refinedstorage:disk_drive");
                    else run.place(pos.west(), "refinedstorage:creative_controller");
                    run.link(id, pos);
                }
                case 6, 7 -> {
                    if (phase == 6) {
                        run.place(pos.west(), "refinedstorage:creative_controller");
                        run.place(pos, "refinedstorage:disk_drive");
                    }
                    try { disk(run.level, run.level.getBlockEntity(pos), phase == 7); }
                    catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                    run.link(id, pos);
                }
            }
            ticks = 0;
            System.out.println("EDIT_TARGET " + phase + " " + METRICS[phase / 2]);
        }
        var task = find(chapter, phase / 2);
        task.measure(team, server);
        long progress = team.getProgress(task);
        if (++ticks > 900) throw new AssertionError("Target " + phase + " progress=" + progress);
        if (ticks > 30 && (phase % 2 == 0 ? progress == 0 : progress >= 20)
                && !Files.exists(ROOT.resolve("active-" + phase))) Files.createFile(ROOT.resolve("active-" + phase));
    }

    private static void disk(ServerLevel level, Object drive, boolean above) throws ReflectiveOperationException {
        var inventory = (Container) drive.getClass().getMethod("getDiskInventory").invoke(drive);
        if (!above) {
            var disk = BuiltInRegistries.ITEM.getValue(Identifier.parse("refinedstorage:1k_storage_disk"));
            var stack = new ItemStack(disk);
            // RS assigns storage identity during a player inventory tick.
            disk.inventoryTick(stack, level, level.getServer().getPlayerList().getPlayerByName("WeftB"), null);
            inventory.setItem(0, stack);
        } else {
            // Resolve the mounted disk itself, so unrelated network storage cannot absorb the test items.
            var disk = (Optional<?>) inventory.getClass().getMethod("resolve", int.class).invoke(inventory, 0);
            String root = "com.refinedmods.refinedstorage.";
            Object stone = Class.forName(root + "common.support.resource.ItemResource")
                    .getConstructor(Item.class).newInstance(Items.STONE);
            var action = Class.forName(root + "api.core.Action");
            var actor = Class.forName(root + "api.storage.Actor");
            var insert = Class.forName(root + "api.storage.InsertableStorage").getMethod("insert",
                    Class.forName(root + "api.resource.ResourceKey"), long.class, action, actor);
            long accepted = (long) insert.invoke(disk.orElseThrow(), stone, 512L,
                    action.getField("EXECUTE").get(null), actor.getField("EMPTY").get(null));
            if (accepted != 512) throw new AssertionError("RS disk accepted " + accepted);
        }
    }

    private static void links(net.minecraft.server.level.ServerPlayer player, net.minecraft.server.level.ServerLevel level,
                              String name, net.minecraft.core.BlockPos first) {
        var server = level.getServer();
        var commands = server.getCommands().getDispatcher();
        var operator = server.createCommandSourceStack();
        var second = first.east();
        level.setBlockAndUpdate(first, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(second, Blocks.BARREL.defaultBlockState());
        String a = first.toShortString().replace(",", "");
        String b = second.toShortString().replace(",", "");
        try {
            if (commands.execute("tp " + name + " " + first.above().toShortString().replace(",", ""), operator) != 1)
                throw new AssertionError("Could not position reader");
            var reader = player.createCommandSourceStack();
            if (commands.execute("questweft bind " + name + " " + a, operator) != 1
                    || commands.execute("questweft add " + name + " " + b, operator) != 1
                    || commands.execute("questweft links", reader) != 1
                    || commands.execute("questweft highlight 2", reader) != 1)
                throw new AssertionError("Reader could not list or highlight a real link");
            try {
                commands.execute("questweft release " + b, reader);
                throw new AssertionError("Non-operator could release a link");
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException denied) {
                if (commands.execute("questweft highlight 2", reader) != 1) throw new AssertionError("Lost link");
            }
            if (commands.execute("questweft release " + b, operator) != 1
                    || commands.execute("questweft highlight 2", reader) != 0
                    || commands.execute("questweft highlight 1", reader) != 1)
                throw new AssertionError("Incorrect links after removal");
            System.out.println("EDIT_LINK_COMMANDS bind=1 add=1 list=1 highlight=1 unauthorized=denied released=0 primary=1");
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException error) {
            throw new AssertionError(error);
        }
    }
}
