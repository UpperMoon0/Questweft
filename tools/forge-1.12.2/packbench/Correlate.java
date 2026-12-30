import java.nio.file.*;
import java.io.PrintWriter;
import java.util.*;
import jdk.jfr.consumer.*;

/** Read offline, without loading game classes. Tick IDs are one-based within the steady interval. */
public final class Correlate {
    private static String stack(RecordedEvent e) {
        if (e.getStackTrace() == null) return "no stack";
        StringJoiner trace = new StringJoiner(" <- ");
        for (RecordedFrame frame : e.getStackTrace().getFrames()) {
            RecordedMethod method = frame.getMethod();
            String owner = method.getType().getName();
            trace.add(owner + "." + method.getName());
            if (owner.startsWith("net.minecraft.server.MinecraftServer") || trace.length() > 600) break;
        }
        return trace.toString();
    }

    private static boolean overlaps(RecordedEvent tick, RecordedEvent event) {
        return !event.getEndTime().isBefore(tick.getStartTime()) && event.getStartTime().isBefore(tick.getEndTime());
    }

    public static void main(String[] args) throws Exception {
        List<RecordedEvent> ticks = new ArrayList<>(), samples = new ArrayList<>(), pauses = new ArrayList<>();
        try (RecordingFile file = new RecordingFile(Paths.get(args[0]))) {
            while (file.hasMoreEvents()) {
                RecordedEvent e = file.readEvent();
                String type = e.getEventType().getName();
                switch (type) {
                    case "questweft.ServerTick": if (e.getInt("sample") > 0) ticks.add(e); break;
                    case "jdk.GCPhasePause": pauses.add(e); break;
                    case "jdk.ExecutionSample":
                    case "jdk.NativeMethodSample":
                        RecordedThread thread = e.getThread("sampledThread");
                        if (thread != null && thread.getJavaName().equals("Server thread")) samples.add(e);
                        break;
                    case "jdk.ThreadPark":
                    case "jdk.JavaMonitorEnter":
                    case "jdk.JavaMonitorWait":
                    case "jdk.FileRead":
                    case "jdk.FileWrite":
                        if (e.getThread() != null && "Server thread".equals(e.getThread().getJavaName())) samples.add(e);
                }
            }
        }
        if (ticks.size() != 200) throw new AssertionError("Expected 200 tick markers, got " + ticks.size());
        ticks.sort(Comparator.comparingInt(e -> e.getInt("sample")));
        long[] game = new long[200];
        String line = Files.readAllLines(Paths.get(args[1])).stream()
                .filter(s -> s.contains("PACKBENCH ") && s.contains(" tickNs=")).findFirst().get();
        String[] expected = line.substring(line.indexOf("tickNs=[") + 8, line.lastIndexOf(']')).split(", ");
        for (int i = 0; i < ticks.size(); i++) {
            RecordedEvent t = ticks.get(i);
            game[i] = t.getLong("gameNanos");
            if (t.getInt("sample") != i + 1 || game[i] != Long.parseLong(expected[i]))
                throw new AssertionError("Tick mismatch " + (i + 1));
        }
        if (args.length == 3) {
            try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Paths.get(args[2])))) {
                out.println("sample,start,game_ns,marker_ns,cpu_ns,observer_wall_ns,observer_cpu_ns,packets,payload_bytes");
                for (RecordedEvent t : ticks) {
                    out.println(t.getInt("sample") + "," + t.getStartTime() + "," + t.getLong("gameNanos")
                            + "," + t.getDuration().toNanos() + "," + t.getLong("cpuNanos")
                            + "," + t.getLong("observerNanos") + "," + t.getLong("observerCpuNanos")
                            + "," + t.getInt("encodedPackets") + "," + t.getInt("encodedBytes"));
                }
                if (out.checkError()) throw new java.io.IOException("Unable to write tick CSV");
            }
        }
        Arrays.sort(game);
        long limit = Math.min(game[195], 50000001L);
        System.out.println("verified=200 over50ms=" + Arrays.stream(game).filter(n -> n > 50000000L).count()
                + " p95Ns=" + game[189] + " p99Ns=" + game[197] + " maxNs=" + game[199]);
        int total = 0, gc = 0;
        for (RecordedEvent t : ticks) {
            boolean show = t.getLong("gameNanos") >= limit;
            if (show) System.out.println("sample=" + t.getInt("sample") + " start=" + t.getStartTime()
                    + " markerNs=" + t.getDuration().toNanos() + " gameNs=" + t.getLong("gameNanos"));
            for (RecordedEvent e : pauses) if (overlaps(t, e)) {
                gc++;
                if (show) System.out.println("  GC pause " + e.getStartTime() + " durationNs=" + e.getDuration().toNanos());
            }
            for (RecordedEvent e : samples) if (overlaps(t, e)) {
                total++;
                if (show) System.out.println("  " + e.getEventType().getName() + " " + e.getStartTime()
                        + " durationNs=" + e.getDuration().toNanos() + " " + stack(e));
            }
        }
        System.out.println("overlappingServerEvents=" + total + " overlappingGCPauses=" + gc);
    }
}
