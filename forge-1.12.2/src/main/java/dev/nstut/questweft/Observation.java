package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.io.DataIn;
import com.feed_the_beast.ftblib.lib.io.DataOut;
import com.feed_the_beast.ftblib.lib.net.MessageToClient;
import com.feed_the_beast.ftblib.lib.net.MessageToServer;
import com.feed_the_beast.ftblib.lib.net.NetworkWrapper;
import com.feed_the_beast.ftbquests.client.ClientQuestFile;
import com.feed_the_beast.ftbquests.quest.QuestData;
import com.feed_the_beast.ftbquests.quest.ServerQuestFile;
import com.feed_the_beast.ftbquests.quest.task.Task;
import dev.nstut.questweft.api.Objective.Problem;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Respond only to the hovering player. Never broadcast readings via FTB progress. */
public final class Observation {
    private static NetworkWrapper channel;
    private final Map<UUID, Request> waiting = new HashMap<>();

    void expire(int tick) {
        if (!waiting.isEmpty()) waiting.values().removeIf(r -> tick - r.tick > 22);
    }

    void sampled(MinecraftServer server, QuestData team, MeasurementTask task, Problem problem,
                 long value, long streak, int misses) {
        if (waiting.isEmpty()) return;
        waiting.forEach((id, request) -> {
            if (request.id != task.id || request.team != team.getTeamUID() || request.answered) return;
            EntityPlayerMP player = server.getPlayerList().getPlayerByUUID(id);
            if (player == null || player.isSpectator() || ServerQuestFile.INSTANCE.getData(player) != team
                    || !task.observable(team)) return;
            Reply reply = request.reply();
            reply.problem = problem;
            reply.value = value;
            reply.streak = streak;
            reply.misses = misses;
            reply.sendTo(player);
        });
    }

    static void register() {
        channel = NetworkWrapper.newWrapper("questweft");
        channel.register(new Request());
        channel.register(new Reply());
    }

    static final class Hover {
        private long requested, received, generation;
        private Reply latest;
        private final java.util.ArrayDeque<Long> readings = new java.util.ArrayDeque<>();

        void history(java.util.List<String> lines) {
            if (readings.size() < 2) return;
            java.util.StringJoiner values = new java.util.StringJoiner(" → ");
            for (long reading : readings) values.add(Long.toString(reading));
            lines.add(new net.minecraft.util.text.TextComponentTranslation("questweft.recent", values.toString()).getFormattedText());
        }

        @SideOnly(Side.CLIENT)
        Reply current(int id, short team) {
            long now = System.nanoTime();
            if (generation == 0) generation = now;
            if (requested == 0 || now - requested >= 500_000_000L) {
                requested = now;
                Request request = new Request();
                request.id = id;
                request.generation = generation;
                request.sendToServer();
            }
            return latest != null && latest.team == team && now - received <= 2_000_000_000L ? latest : null;
        }

        void receive(Reply reply) {
            if (generation == 0 || generation != reply.generation) return;
            long now = System.nanoTime();
            if (latest == null || latest.team != reply.team || latest.id != reply.id || reply.value < 0
                    || now - received > 2_000_000_000L) readings.clear();
            if (reply.value >= 0 && (readings.isEmpty() || readings.peekLast() != reply.value)) {
                if (readings.size() == 6) readings.removeFirst();
                readings.addLast(reply.value);
            }
            latest = reply;
            received = now;
        }
    }

    public static final class Request extends MessageToServer {
        int id, tick;
        short team;
        long generation;
        boolean answered;

        Reply reply() {
            answered = true;
            Reply reply = new Reply();
            reply.team = team;
            reply.id = id;
            reply.generation = generation;
            return reply;
        }

        @Override public NetworkWrapper getWrapper() { return channel; }
        @Override public void writeData(DataOut out) { out.writeInt(id); out.writeLong(generation); }
        @Override public void readData(DataIn in) { id = in.readInt(); generation = in.readLong(); }

        @Override public void onMessage(EntityPlayerMP player) {
            ServerQuestFile file = ServerQuestFile.INSTANCE;
            if (file == null || player.isSpectator()) return;
            tick = player.getServer().getTickCounter();
            Observation state = Bindings.of(player.getServer()).observations;
            Request last = state.waiting.get(player.getUniqueID());
            if (last != null && tick - last.tick < 5) return;
            answered = true;
            state.waiting.put(player.getUniqueID(), this);
            QuestData data = file.getData(player);
            Task task = file.getTask(id);
            if (data == null) return;
            team = data.getTeamUID();
            if (task instanceof ProcessingTask) {
                ProcessingTask order = (ProcessingTask) task;
                if (!order.observable(data)) return;
                Reply reply = reply();
                if (!task.quest.canStartTasks(data)) reply.problem = Problem.LOCKED;
                else order.describe(data, player.getServer(), reply);
                reply.sendTo(player);
                return;
            }
            if (!(task instanceof MeasurementTask) || !((MeasurementTask) task).observable(data)) return;
            if (task.quest.canStartTasks(data)) answered = false;
            else {
                Reply reply = reply();
                reply.problem = Problem.LOCKED;
                reply.sendTo(player);
            }
        }
    }

    public static final class Reply extends MessageToClient {
        int id;
        short team;
        long value = -1;
        long streak, generation;
        int misses;
        Problem problem = Problem.WAITING;

        @Override public NetworkWrapper getWrapper() { return channel; }
        @Override public void writeData(DataOut out) {
            out.writeInt(id);
            out.writeShort(team);
            out.writeLong(value);
            out.writeLong(streak);
            out.writeLong(generation);
            out.writeInt(misses);
            out.writeByte(problem.ordinal());
        }

        @Override public void readData(DataIn in) {
            id = in.readInt();
            team = in.readShort();
            value = in.readLong();
            streak = in.readLong();
            generation = in.readLong();
            misses = in.readInt();
            int index = in.readByte();
            Problem[] problems = Problem.values();
            problem = index >= 0 && index < problems.length ? problems[index] : Problem.UNKNOWN;
        }

        @Override @SideOnly(Side.CLIENT) public void onMessage() {
            if (!ClientQuestFile.existsWithTeam() || ClientQuestFile.INSTANCE.self.getTeamUID() != team) return;
            Task task = ClientQuestFile.INSTANCE.getTask(id);
            if (task instanceof MeasurementTask)
                ((MeasurementTask) task).receive(ClientQuestFile.INSTANCE.self, this);
            else if (task instanceof ProcessingTask)
                ((ProcessingTask) task).receive(ClientQuestFile.INSTANCE.self, this);
        }
    }
}
