package example;

import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import dev.nstut.questweft.api.Metrics;
import dev.nstut.questweft.api.Processing;
import net.minecraft.tileentity.FurnaceTileEntity;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.event.server.FMLServerStartedEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import java.util.Arrays;

/** Standalone example mod. No access to Questweft internals or test classes. */
@Mod("policy_example")
public final class Example {
    private static final String METRIC = "policy_example:furnaces";
    private static final Metrics.Policy POLICY = new Metrics.Policy() {
        @Override public int interval() { return 5; }
        @Override public String filterLabel() { return "policy_example.grouping"; }
        @Override public String problem(String field) {
            return field.isEmpty() || field.equals("pairs") ? "" : "policy_example.bad_group";
        }
        @Override public boolean accepts(long reading, String field) {
            return !field.equals("pairs") || reading % 2 == 0;
        }
        @Override public ITextComponent quantity(long n) {
            return new TranslationTextComponent("policy_example.amount", n);
        }
        @Override public String formatProgress(long n, long max) { return n + "x"; }
    };

    public Example() {
        FMLJavaModLoadingContext.get().getModEventBus().addListener(this::setup);
        MinecraftForge.EVENT_BUS.addListener(this::started);
    }

    private void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            Metrics.register(METRIC, "minecraft:block/furnace_front",
                    (source, field) -> source instanceof FurnaceTileEntity ? 1L : -1L,
                    source -> source, POLICY);
            Processing.register("policy_example:batch", "minecraft:item/iron_ingot");
        });
    }

    private void started(FMLServerStartedEvent event) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        Quest quest = new Quest(new Chapter(file, file.defaultChapterGroup));
        Task task = TaskType.createTask(quest, METRIC);
        task.readData(SNBT.readLines(Arrays.asList("{", "filter: \"pairs\"", "threshold: 4L", "}")));
        if (task.autoSubmitOnPlayerTick() != 5 || !task.formatProgress(null, 2).equals("2x")
                || !task.formatMaxProgress().equals("4x") || POLICY.accepts(3, "pairs")
                || !POLICY.accepts(4, "pairs") || POLICY.problem("bogus").isEmpty()
                || TaskType.createTask(quest, "policy_example:batch") == null)
            throw new AssertionError("Policy or operation registration failed");
        task.readData(SNBT.readLines(Arrays.asList("{", "duration: 1200", "}")));
        if (task.autoSubmitOnPlayerTick() != 1 || task.getMaxProgress() != 1200)
            throw new AssertionError("Sustained timer must sample every tick");
        System.out.println("POLICY_OK instant=5 progress=2x/4x pairs=even sustained=1 duration=1200 kubejs="
                + ModList.get().isLoaded("kubejs") + " rhino=" + ModList.get().isLoaded("rhino"));
    }
}
