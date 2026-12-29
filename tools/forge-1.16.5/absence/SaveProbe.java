package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.CustomTask;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/** Disposable build only. Observe existing IDs and request normal FTB persistence. */
@Mod.EventBusSubscriber(modid = "questweft")
public final class SaveProbe {
    private static int ticks;

    private static void checkSync(Task task) {
        CompoundNBT reply = new CompoundNBT();
        task.writeData(reply);
        if (reply.contains("filter") || reply.contains("type") || reply.contains("threshold")
                || !reply.getString("title").startsWith("Restore Refined Storage"))
            throw new AssertionError("Unexpected editor data " + reply);
        PacketBuffer buffer = new PacketBuffer(Unpooled.buffer());
        try {
            task.writeNetData(buffer);
            CustomTask client = new CustomTask(task.quest);
            client.readNetData(buffer);
            if (buffer.isReadable() || client.getMaxProgress() != task.getMaxProgress()
                    || client.enableButton || !client.title.equals(task.title)
                    || task.checkOnLogin() || task.autoSubmitOnPlayerTick() != 0)
                throw new AssertionError("Invalid placeholder sync");
            System.out.println("RS_CHECK wire " + task.getCodeString() + " inert editor-safe");
        } finally {
            buffer.release();
        }
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ++ticks != 40) return;
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        System.out.println("RS_CHECK mod=" + ModList.get().isLoaded("refinedstorage")
                + " adapter=" + ModList.get().isLoaded("questweft_refined_storage"));
        for (TeamData team : file.getAllData()) {
            for (String id : System.getProperty("probe.tasks").split(",")) {
                Task t = file.getTask(Long.parseUnsignedLong(id, 16));
                if (t != null && t.getClass().getSimpleName().equals("StoredObjective")) checkSync(t);
                System.out.println("RS_CHECK " + team.uuid + " " + id + " " + (t == null ? "MISSING" :
                        t.getType().id + " " + t.getClass().getSimpleName() + " "
                        + team.getProgress(t) + "/" + t.getMaxProgress() + " completed=" + team.isCompleted(t)));
            }
            team.save();
        }
        file.save();
        file.saveNow();
        System.out.println("RS_CHECK saved");
    }
}
