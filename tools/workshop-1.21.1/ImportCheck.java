package example;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod("weftworkshop")
@EventBusSubscriber(modid = "weftworkshop")
public final class ImportCheck {
    private static boolean done;
    @SubscribeEvent public static void inspect(ServerTickEvent.Post event) throws Exception {
        var server = event.getServer();
        var path = Path.of("disposable-import.tsv");
        if (done || !Files.exists(path) || server.usesAuthentication() || !server.isDedicatedServer()) return;
        done = true;
        var file = ServerQuestFile.INSTANCE;
        var expected = Files.readAllLines(path);
        for (var row : expected) {
            var fields = row.split("\\t");
            var task = file.getTask(Long.parseUnsignedLong(fields[0], 16));
            var key = net.minecraft.resources.ResourceLocation.parse(fields[1]);
            if (task == null || task.getType() != TaskTypes.TYPES.get(key) || task.getMaxProgress() < 1
                    || task.getMaxProgress() == Long.MAX_VALUE) throw new AssertionError(row);
            System.out.println("IMPORT " + row + " max=" + task.getMaxProgress());
        }
        file.markDirty();
        file.saveNow();
        System.out.println("IMPORT_PASS count=" + expected.size());
        server.halt(false);
    }
}
