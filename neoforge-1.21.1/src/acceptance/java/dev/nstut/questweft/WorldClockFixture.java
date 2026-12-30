package dev.nstut.questweft;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/** GameTestServer creates a fresh PrimaryLevelData even when it reuses world/data. */
@EventBusSubscriber(modid = "questweft")
public final class WorldClockFixture {
    @SubscribeEvent
    public static void restore(ServerAboutToStartEvent event) {
        if (!(event.getServer() instanceof GameTestServer server)) return;
        var path = server.getWorldPath(LevelResource.ROOT).resolve("level.dat");
        if (!Files.exists(path)) return;
        try {
            var data = NbtIo.readCompressed(path, NbtAccounter.create(16L << 20)).getCompound("Data");
            if (!data.contains("Time", Tag.TAG_LONG)) throw new IllegalStateException("Missing world clock");
            long time = data.getLong("Time");
            server.getWorldData().overworldData().setGameTime(time);
            System.out.println("Questweft GameTest world clock restored from level.dat at " + time);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
