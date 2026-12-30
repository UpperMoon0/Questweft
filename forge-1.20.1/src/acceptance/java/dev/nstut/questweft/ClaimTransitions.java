package dev.nstut.questweft;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Loaded only when the pinned FTB Chunks jar is present. */
final class ClaimTransitions {
    static void run(GameTestHelper test) {
        var level = test.getLevel();
        var server = level.getServer();
        var source = server.createCommandSourceStack();
        // A claim covers a whole chunk. Keep other parallel GameTest structures outside it.
        var pos = test.absolutePos(new BlockPos(1, 1, 1)).offset(160, 0, 0);
        level.getChunkAt(pos);
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        var barrel = (BarrelBlockEntity) level.getBlockEntity(pos);
        barrel.setItem(0, new ItemStack(Items.BREAD, 7));
        var chunk = new ChunkDimPos(level, barrel.getBlockPos());
        var chunks = FTBChunksAPI.api().getManager();
        var manager = TeamManagerImpl.INSTANCE;
        var a = UUID.nameUUIDFromBytes("OfflinePlayer:WeftA".getBytes(StandardCharsets.UTF_8));
        var b = UUID.nameUUIDFromBytes("OfflinePlayer:WeftB".getBytes(StandardCharsets.UTF_8));
        manager.playerLoggedIn(null, a, "WeftA");
        manager.playerLoggedIn(null, b, "WeftB");
        var first = chunks.getOrCreateData(manager.getTeamForPlayerID(a).orElseThrow());
        var second = chunks.getOrCreateData(manager.getTeamForPlayerID(b).orElseThrow());
        var file = ServerQuestFile.INSTANCE;
        var state = Bindings.of(server);
        var team = file.getOrCreateTeamData(a);
        var rival = file.getOrCreateTeamData(b);
        var quest = new Quest(13331, new Chapter(13332, file, new ChapterGroup(13333, file)));
        var type = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:items"));
        var terms = new CompoundTag();
        terms.putLong("threshold", 16);
        terms.putString("filter", "minecraft:bread");
        terms.putString("scope", "LINKED");
        var linked = (MeasurementTask) type.createTask(13334, quest);
        linked.readData(terms);
        terms.putString("scope", "CLAIMED");
        var claim = (MeasurementTask) type.createTask(13335, quest);
        claim.readData(terms);
        test.assertTrue(state.bind(a, barrel) && !state.add(a, barrel) && !state.add(b, barrel), "Duplicate binding");
        for (var data : java.util.List.of(first, second)) {
            data.setExtraClaimChunks(1);
            ((dev.ftb.mods.ftbchunks.data.ChunkTeamDataImpl) data).updateLimits();
        }
        var result = first.claim(source, chunk, false);
        test.assertTrue(result.isSuccess() && a.equals(Claims.owner(barrel)), "Cannot claim " + result.getResultId());
        linked.measure(team, server);
        claim.measure(team, server);
        claim.measure(rival, server);
        test.assertTrue(team.getProgress(linked) == 7 && team.getProgress(claim) == 7 && rival.getProgress(claim) == 0,
                "Initial overlap " + team.getProgress(linked) + "/" + team.getProgress(claim) + "/" + rival.getProgress(claim));
        var matches = new java.util.ArrayList<String>();
        state.list(a, "barrel", (index, text) -> matches.add(text));
        state.list(a, "mekanism", (index, text) -> matches.add(text));
        test.assertTrue(matches.size() == 1 && state.link(a, 1) == barrel && state.link(b, 1) == null, "Link search");
        test.assertTrue(first.unclaim(source, chunk, false).isSuccess() && second.claim(source, chunk, false).isSuccess(),
                "Claim transfer");
        linked.measure(team, server);
        claim.measure(team, server);
        claim.measure(rival, server);
        state.list(a, "barrel", (index, text) -> matches.add(text));
        test.assertTrue(matches.size() == 1 && state.link(a, 1) == null, "Stale highlight or search result");
        test.assertTrue(state.terminal(a) == null && state.backingStatus(a, barrel) == Observation.Status.DENIED,
                "Old owner retained terminal control");
        test.assertTrue(team.getProgress(linked) == 0 && team.getProgress(claim) == 0 && rival.getProgress(claim) == 7,
                "Claim transfer retained stale readings " + team.getProgress(linked) + "/" + team.getProgress(claim)
                        + "/" + rival.getProgress(claim));
        test.assertTrue(second.unclaim(source, chunk, false).isSuccess(), "Unclaim");
        linked.measure(team, server);
        claim.measure(rival, server);
        test.assertTrue(team.getProgress(linked) == 7 && rival.getProgress(claim) == 0 && state.terminal(a) == barrel,
                "Release did not restore original link");
        state.bind(a, null);
        level.removeBlock(pos, false);
        System.out.println("Questweft same-tick FTB Chunks linked/claimed/rival 7/7/0 to 0/0/7 to 7/0/0, duplicate link refused");
    }
}
