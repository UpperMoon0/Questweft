package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.config.LongConfig;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.net.EditObjectMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import static dev.nstut.questweft.Loopback.*;

@Mod.EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class LoopbackClient {
    private static final String STAGE = System.getProperty("weft.client", "");
    private static boolean sent;

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || STAGE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        String name = mc.getUser().getName();
        boolean first = name.equals("WeftA");
        boolean initial = STAGE.equals("first");
        if (seen("stop-" + STAGE) || (initial && first && seen("accepted"))) {
            mc.stop();
            return;
        }
        ClientQuestFile file = ClientQuestFile.INSTANCE;
        if (mc.player == null || mc.level == null || file == null || file.self == null || file.self.isLocked()) return;
        MeasurementTask stock = (MeasurementTask)file.getTask(STOCK);
        if (stock == null) return;
        if (seen("crossing") && seen("restored")) {
            MeasurementTask held = (MeasurementTask) file.getTask(HELD);
            check(held != null && held.getMaxProgress() == 40, "Sustained goal missing after restart");
            long current = file.self.getProgress(stock);
            check(stock.getMaxProgress() == 96, "Edited target changed");
            if (!first && current == 96 && file.self.isCompleted(stock)) {
                if (file.self.isCompleted(held) && file.self.getProgress(held) == 40) mark("above");
                return;
            }
            if (!first && current == 95 && !file.self.isCompleted(stock) && !seen("below")) {
                List<String> reading = new ArrayList<>();
                (seen("instant") ? held : stock).addMouseOverText(new TooltipList() {
                    @Override public void add(ITextComponent text) { reading.add(text.getString()); }
                }, file.self);
                if (reading.contains("Current 95 items · Target 96 items")) {
                    System.out.println("WEFT_TOOLTIP WeftB-below " + reading);
                    if (!seen("instant")) mark("instant");
                    else if (reading.stream().anyMatch(line -> line.contains("40 of 40 ticks left"))) mark("below");
                }
            }
            if (first && seen("above") && file.self.getProgress(held) == 0 && current == 37 && !file.self.isCompleted(stock)) mark("isolated");
            return;
        }
        if (file.self.getProgress(stock) != (first ? 37 : 5)) return;
        long target = stock.getMaxProgress();
        check(target == 96 || (initial && target == 64), "Goal mismatch");
        List<String> lines = new ArrayList<>();
        stock.addMouseOverText(new TooltipList() {
            @Override public void add(ITextComponent text) { lines.add(text.getString()); }
        }, file.self);
        String expected = "Current " + (first ? 37 : 5) + " items · Target " + target + " items";
        if (!lines.contains(expected)) return;
        String tag = name + "-" + (initial && target == 96 ? "edited" : STAGE);
        if (!seen(tag)) {
            System.out.println("WEFT_TOOLTIP " + tag + " " + lines);
            mark(tag);
        }
        if (first && !sent && (!initial || seen("WeftB-first"))) {
            sent = true;
            if (initial) {
                check(target == 64, "Wrong initial goal");
                ConfigGroup root = new ConfigGroup("ftbquests");
                ConfigGroup fields = stock.createSubGroup(root);
                stock.getConfig(fields);
                LongConfig goal = (LongConfig)fields.getValues().stream().filter(v -> v.id.equals("threshold")).findFirst().get();
                goal.setCurrentValue(96L);
                root.save(true);
                check(stock.getMaxProgress() == 96, "Editor rejected goal");
                new EditObjectMessage(stock).sendToServer();
            }
            mc.player.chat(PAYMENT);
            mc.player.chat(PAYMENT);
            mc.player.chat("/weft_seen");
        }
    }
}
