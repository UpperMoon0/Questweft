import java.nio.file.Path;
import java.nio.file.Paths;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Exercise each pinned FTB reader without starting a game or creating a quest book. */
public final class ChapterReader {
    public static void main(String[] args) throws Exception {
        String target = args[0];
        boolean legacy = target.equals("forge-1.12.2");
        boolean json = target.equals("neoforge-26.1.2");
        String reader = legacy ? "com.feed_the_beast.ftbquests.util.SNBT"
                : json ? "dev.ftb.mods.ftblibrary.json5.Json5Util" : "dev.ftb.mods.ftblibrary.snbt.SNBT";
        Method load = Class.forName(reader).getMethod(json ? "load" : "read", legacy ? java.io.File.class : Path.class);
        Pattern ids = Pattern.compile("\"([0-9A-Fa-f]{8}|[0-9A-Fa-f]{16}|questweft[\\w]*:[\\w]+)\"");
        if (args.length < 2) throw new IllegalArgumentException("Missing chapters");
        for (int i = 1; i < args.length; i++) {
            Path file = Paths.get(args[i]);
            Object result = load.invoke(null, legacy ? file.toFile() : file);
            if (result == null) throw new AssertionError(file);
            String parsed = result.toString();
            if (parsed.length() <= 2) throw new AssertionError("Empty result " + file);
            Matcher keys = ids.matcher(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
            while (keys.find()) {
                if (!parsed.contains(keys.group(1))) throw new AssertionError(file + " lost " + keys.group(1));
            }
            System.out.println(target + " " + reader + " " + file.getFileName());
        }
    }
}
