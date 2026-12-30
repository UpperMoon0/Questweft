package dev.nstut.questweft;

import com.feed_the_beast.ftbquests.FTBQuests;
import com.feed_the_beast.ftbquests.net.edit.MessageCreateTaskAt;
import com.feed_the_beast.ftbquests.quest.*;
import com.feed_the_beast.ftbquests.quest.task.CustomTask;
import com.feed_the_beast.ftbquests.quest.task.Task;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

/** Server-only fixture. Only creates a blank chapter. All tasks must arrive through FTB. */
@Mod.EventBusSubscriber(modid = "qwdiagnostic")
public final class AuthorServer {
    private static final AtomicInteger packets = new AtomicInteger();
    private static boolean ready, granted, done;
    private static int seen, idle;
    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || !new File("authoring").isFile()) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        check(server.isDedicatedServer() && !server.isServerInOnlineMode(), "Disposable offline server only");
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (file == null) return;
        boolean missing = new File("missing").isFile(), reader = new File("reader").isFile();
        if (!ready) {
            if (!reader && !missing) {
                check(file.chapters.isEmpty(), "Requires clean config");
                Chapter blank = new Chapter(file);
                blank.id = 0x654001;
                blank.title = "Workshop";
                file.chapters.add(blank);
                file.refreshIDMap();
                file.saveNow();
            }
            check(file.chapters.size() == 1, "Unexpected chapter count");
            check(file.chapters.get(0).quests.size() == (missing || reader ? 5 : 0), "Unexpected quest count");
            if (missing) {
                check(!Loader.isModLoaded("refinedstorage") && !Loader.isModLoaded("questweft_refined_storage"),
                        "RS must be absent");
                int unknown = 0;
                for (Quest q : file.chapters.get(0).quests) if (q.tasks.get(0) instanceof CustomTask) unknown++;
                check(unknown == 1, "Expected FTB missing task fallback");
                System.out.println("AUTHOR_MISSING unknown=" + unknown);
            }
            new MessageCreateTaskAt().getWrapper().getChannel(Side.SERVER).pipeline()
                    .addBefore(MessageCreateTaskAt.class.getName(), "authorCounter", new ChannelInboundHandlerAdapter() {
                        @Override public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
                            if (msg instanceof MessageCreateTaskAt)
                                System.out.println("AUTHOR_PACKET MessageCreateTaskAt " + packets.incrementAndGet());
                            ctx.fireChannelRead(msg);
                        }
                    });
            ready = true;
            System.out.println("AUTHOR_READY quests=" + file.chapters.get(0).quests.size());
        }
        Chapter chapter = file.chapters.get(0);
        if (new File("finish").isFile()) {
            if (!reader && server.getPlayerList().getPlayers().isEmpty() && ++idle > 32) {
                System.out.println("AUTHOR_EXIT packets=" + packets.get() + " quests=" + chapter.quests.size());
                server.initiateShutdown();
            }
            return;
        }
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            String name = reader ? "WeftB" : "WeftA";
            check(player.getUniqueID().equals(UUID.nameUUIDFromBytes(("OfflinePlayer:" + name)
                    .getBytes(StandardCharsets.UTF_8))), "Wrong UUID");
            if (player.ticksExisted < 8) continue;
            if (!granted) {
                check(!player.canUseCommand(2,"questweft"), "Unexpected operator");
                if (!reader && !FTBQuests.canEdit(player))
                    check(server.getCommandManager().executeCommand(server, "ftbquests editing_mode true " + name) == 1,
                            "Could not enable editing");
                check(FTBQuests.canEdit(player) == !reader, "Bad role");
                System.out.println("AUTHOR_ROLE " + name + " edit=" + !reader + " uuid=" + player.getUniqueID());
                granted = true;
            }
            if (new File("cancel").isFile() && !new File("cancel-ok").exists()) {
                check(packets.get() == 0 && chapter.quests.size() == (missing ? 5 : 0), "Cancel submitted");
                System.out.println("AUTHOR_CANCEL packets=0 quests=" + chapter.quests.size());
                new File("cancel-ok").createNewFile();
            }
            if (reader || missing) {
                check(packets.get() == 0, "Unexpected creation");
                continue;
            }
            while (seen < chapter.quests.size()) {
                Quest q = chapter.quests.get(seen);
                check(q.tasks.size() == 1 && packets.get() >= seen + 1, "Task missing");
                Task task = q.tasks.get(0);
                NBTTagCompound tag = new NBTTagCompound();
                task.writeData(tag);
                check(tag.getInteger("duration") == 100 && tag.getLong("threshold") > 0, "Incorrect goal");
                System.out.println("AUTHOR_STORED " + task.getCodeString() + " " + task.getType().getRegistryName()
                        + " x=" + q.x + " y=" + q.y + " " + tag);
                seen++;
            }
            if (!done && seen == 5) {
                check(packets.get() == 5, "Expected five creation packets");
                file.saveNow();
                new File("saved").createNewFile();
                done = true;
            }
        }
    }
}
