package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import net.minecraft.gametest.framework.*;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@GameTestHolder("questweft")
@PrefixGameTestTemplate(false)
public final class ProviderGameTest {
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void preserve(GameTestHelper test) {
        var server = test.getLevel().getServer();
        if (!(server instanceof GameTestServer)) throw new IllegalStateException("Disposable GameTest only");
        String phase = System.getProperty("questweft.provider");
        boolean absent = "absent".equals(phase);
        var mods = ModList.get();
        for (String mod : new String[]{"refinedstorage", "questweft_refined_storage"}) {
            System.out.println("PROVIDER_MOD " + phase + " " + mod + " loaded=" + mods.isLoaded(mod));
            test.assertTrue(mods.isLoaded(mod) != absent, "Unexpected mod " + mod);
        }
        var file = ServerQuestFile.INSTANCE;
        var chapter = file.getChapter(0x201300);
        test.assertTrue(chapter != null && chapter.getQuests().size() == 7, "Lost chapter or unrelated quests");
        var team = file.getOrCreateTeamData(UUID.nameUUIDFromBytes("OfflinePlayer:WeftB".getBytes(StandardCharsets.UTF_8)));
        int other = 0, dormant = 0;
        for (var quest : chapter.getQuests()) {
            test.assertTrue(quest.getTasks().size() == 1, "Task count");
            var task = quest.getTasks().iterator().next();
            var key = task.getType().getTypeId();
            var tag = new net.minecraft.nbt.CompoundTag();
            task.writeData(tag);
            boolean rs = key.getNamespace().equals("questweft_refined_storage")
                    || tag.getString("type").startsWith("questweft_refined_storage:");
            if (rs && absent) {
                test.assertTrue(task instanceof MissingProviderTask && task.autoSubmitOnPlayerTick() == 0,
                        "Missing task must be inert");
                dormant++;
                var copy = new dev.ftb.mods.ftbquests.quest.task.CustomTask(task.id, quest);
                var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
                try {
                    task.writeNetData(buffer);
                    copy.readNetData(buffer);
                    test.assertTrue(!buffer.isReadable() && copy.getMaxProgress() == 1200, "Custom task wire mismatch");
                } finally {
                    buffer.release();
                }
            } else {
                test.assertTrue(task instanceof MeasurementTask, "Expected active provider for " + key);
                if (!rs) other++;
            }
            if (phase.equals("seed")) {
                test.assertTrue(task instanceof MeasurementTask, "Seed missing a provider");
                team.setProgress(task, rs ? 17 : 23);
            }
            test.assertTrue(team.getProgress(task) == (rs ? 17 : 23) && task.getMaxProgress() == 1200
                    && !team.isCompleted(task), "Progress changed or prematurely completed " + key);
            System.out.println("PROVIDER_TASK " + phase + " " + task.getCodeString() + " " + key
                    + " " + task.getClass().getSimpleName() + " progress=" + team.getProgress(task));
        }
        test.assertTrue(other == 5 && dormant == (absent ? 2 : 0), "Wrong active task count");
        System.out.println("PROVIDER_UNRELATED " + other + " dormant=" + dormant);
        team.markDirty();
        file.markDirty();
        file.saveNow();
        System.out.println("PROVIDER_SAVED " + phase);
        test.succeed();
    }
}
