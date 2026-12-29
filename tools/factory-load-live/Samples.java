import java.nio.file.Path;
import jdk.jfr.consumer.RecordingFile;

/** Write only timestamps, pause durations and sampled server frames from the controlled run. */
public final class Samples {
    public static void main(String[] args) throws Exception {
        try (var recording = new RecordingFile(Path.of(args[0]))) {
            while (recording.hasMoreEvents()) {
                var e = recording.readEvent();
                switch (e.getEventType().getName()) {
                    case "jdk.GCPhasePause" ->
                        System.out.println(e.getStartTime().toEpochMilli() + "\t" + e.getDuration().toNanos() + "\tGC");
                    case "jdk.ExecutionSample" -> {
                        var thread = e.getThread("sampledThread");
                        if (thread == null || !"Server thread".equals(thread.getJavaName()) || e.getStackTrace() == null) continue;
                        var frames = e.getStackTrace().getFrames().stream().limit(8)
                                .map(frame -> frame.getMethod().getType().getName() + "." + frame.getMethod().getName())
                                .toList();
                        System.out.println(e.getStartTime().toEpochMilli() + "\t0\t" + String.join(" > ", frames));
                    }
                }
            }
        }
    }
}
