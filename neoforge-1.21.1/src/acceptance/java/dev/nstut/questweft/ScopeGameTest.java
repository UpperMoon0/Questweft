package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.*;
import java.util.UUID;

@GameTestHolder("questweft")
@PrefixGameTestTemplate(false)
public class ScopeGameTest {
    @GameTest(template = "empty")
    public static void linkedBarrels(GameTestHelper test) {
        var level = test.getLevel();
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, Blocks.BARREL);
        test.setBlock(pos.east(), Blocks.BARREL);
        var first = (BarrelBlockEntity) level.getBlockEntity(test.absolutePos(pos));
        var second = (BarrelBlockEntity) level.getBlockEntity(test.absolutePos(pos.east()));
        var file = ServerQuestFile.INSTANCE;
        var quest = new Quest(41001, new Chapter(41002, file, new ChapterGroup(41003, file)));
        var type = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:items"));
        var data = new TeamData(UUID.randomUUID(), file);
        var team = data.getTeamId();
        var bindings = Bindings.of(level.getServer());
        test.assertTrue(bindings.toggle(team, first).equals("questweft.denied"), "Unowned block accepted");
        first.getPersistentData().putUUID("questweft:team", team);
        test.assertTrue(bindings.toggle(team, first).equals("questweft.linked"), "Link failed");
        test.assertTrue(bindings.add(team, second) && !bindings.add(team, second), "Duplicate link accepted");
        first.setItem(0, new ItemStack(Items.BREAD, 12));
        second.setItem(0, new ItemStack(Items.BREAD, 23));
        String[] modes = {"SINGLE","LINKED","RADIUS","RADIUS","AREA","DIMENSION","LINKED","LINKED","INVALID","CLAIMED"};
        int[] expected = {12,35,12,35,23,35,23,12,0,0};
        for (int i = 0; i < modes.length; i++) {
            var task = (MeasurementTask) type.createTask(41100 + i, quest);
            CompoundTag config = new CompoundTag();
            config.putLong("threshold", 100);
            config.putString("filter", "minecraft:bread");
            config.putString("scope", modes[i]);
            config.putString("dimension", level.dimension().location().toString());
            config.putInt("radius", i == 2 ? 0 : 1);
            config.putString("corners", second.getBlockPos().toShortString() + " " + second.getBlockPos().toShortString());
            config.putString("aggregation", i == 6 ? "HIGHEST" : i == 7 ? "LOWEST" : "SUM");
            task.readData(config, level.registryAccess());
            task.measure(data, level.getServer());
            test.assertTrue(data.getProgress(task) == expected[i], modes[i] + " got " + data.getProgress(task));
        }
        test.assertTrue(bindings.release(level.dimension(), first.getBlockPos()), "Primary release failed");
        test.assertTrue(!bindings.add(UUID.randomUUID(), second), "Secondary lost ownership");
        bindings.bind(team, null);
        UUID originalPlayer = UUID.randomUUID();
        UUID newParty = UUID.randomUUID();
        first.getPersistentData().putUUID("questweft:placer", originalPlayer);
        test.assertTrue(bindings.add(team, first), "Old party link failed");
        test.assertTrue(bindings.toggle(newParty, first, UUID.randomUUID()).equals("questweft.denied"), "Foreign takeover");
        test.assertTrue(bindings.toggle(newParty, first, originalPlayer).equals("questweft.linked"), "Placer cannot move link");
        test.assertTrue(newParty.equals(Placements.team(first)), "Stale placement team");
        bindings.bind(newParty, null);
        if (net.neoforged.fml.ModList.get().isLoaded("ftbchunks")) {
            second.clearContent();
            checkClaim(test, first, quest);
        }
        test.succeed();
    }

    private static void checkClaim(GameTestHelper test, BarrelBlockEntity first, Quest quest) {
        var level = test.getLevel();
        var command = level.getServer().createCommandSourceStack();
        var teams = dev.ftb.mods.ftbteams.api.FTBTeamsAPI.api().getManager();
        try {
            var team = teams.createServerTeam(command, "Scope " + UUID.randomUUID().toString().substring(0,8), null, null);
            var state = Bindings.of(level.getServer());
            var priorOwner = Placements.team(first);
            test.assertTrue(state.add(priorOwner, first), "Old link missing");
            var claims = dev.ftb.mods.ftbchunks.api.FTBChunksAPI.api().getManager().getOrCreateData(team);
            var chunk = new dev.ftb.mods.ftblibrary.math.ChunkDimPos(level, first.getBlockPos());
            test.assertTrue(claims.claim(command, chunk, false).isSuccess(), "Test team could not claim chunk");
            try {
                var data = new TeamData(team.getId(), ServerQuestFile.INSTANCE);
                var task = (MeasurementTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:items")).createTask(42101, quest);
                var tag = new CompoundTag();
                tag.putString("scope", "CLAIMED");
                tag.putString("filter", "minecraft:carrot");
                tag.putLong("threshold", 100);
                first.setItem(0, new ItemStack(Items.CARROT, 28));
                task.readData(tag, level.registryAccess());
                task.measure(data, level.getServer());
                test.assertTrue(data.getProgress(task) == 28, "Claim-only discovery missed stored carrots");
                test.assertTrue(state.toggle(team.getId(), first).equals("questweft.linked"), "Claim did not supersede stale link");
                test.assertTrue(state.toggle(priorOwner, first).equals("questweft.denied"), "Previous owner stole linked claim");
            } finally {
                state.bind(team.getId(), null);
                state.bind(priorOwner, null);
                claims.unclaim(command, chunk, false);
            }
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
}
