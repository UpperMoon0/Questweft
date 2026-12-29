package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.nio.file.*;

@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class LoopbackClient {
    private static boolean paid, claimed;
    private static long sent = -1, waitingSince;
    private static dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen book;
    private static int hoverTicks, repair;
    private static long hoverNanos, hoverCalls;
    private static dev.ftb.mods.ftbquests.client.gui.quests.TaskButton findStock(
            dev.ftb.mods.ftblibrary.ui.Panel panel) throws ReflectiveOperationException {
        for (var widget : panel.getWidgets()) {
            if (widget instanceof dev.ftb.mods.ftbquests.client.gui.quests.TaskButton button) {
                var field = dev.ftb.mods.ftbquests.client.gui.quests.TaskButton.class.getDeclaredField("task");
                field.setAccessible(true);
                if (((dev.ftb.mods.ftbquests.quest.task.Task) field.get(button)).id == Loopback.STOCK) return button;
            } else if (widget instanceof dev.ftb.mods.ftblibrary.ui.Panel child) {
                var found = findStock(child);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean capture(Minecraft mc, dev.ftb.mods.ftbquests.quest.task.Task stock, String label)
            throws ReflectiveOperationException {
        if (book == null) {
            book = ClientQuestFile.openGui(stock.getQuest(), true);
            return false;
        }
        var button = findStock(book.viewQuestPanel);
        if (button == null) return false;
        var window = mc.getWindow();
        double x = (button.getX() + button.getWidth() * 0.5) * window.getScreenWidth() / window.getGuiScaledWidth();
        double y = (button.getY() + button.getHeight() * 0.5) * window.getScreenHeight() / window.getGuiScaledHeight();
        var move = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
        move.setAccessible(true);
        move.invoke(mc.mouseHandler, window.getWindow(), x, y);
        if (!button.isMouseOver() || ++hoverTicks < 24) return false;
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, "stock-" + label + ".png", mc.getMainRenderTarget(),
                text -> System.out.println("QUESTWEFT_HOVER " + text.getString()));
        hoverTicks = 0;
        return true;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) throws Exception {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        var file = ClientQuestFile.INSTANCE;
        if (file == null || file.selfTeamData == null || file.selfTeamData.isLocked()) return;
        var stock = file.getTask(Loopback.STOCK);
        var output = file.getTask(Loopback.OUTPUT);
        if (stock == null || output == null) return;
        var name = mc.getUser().getName();
        boolean firstTeam = name.equals("WeftA");
        boolean rejoin = Boolean.getBoolean("questweft.rejoin");
        var root = Path.of(System.getProperty("questweft.loopbackDir"));
        long items = file.selfTeamData.getProgress(stock);
        if (Boolean.getBoolean("questweft.restart")) {
            if (!name.equals("WeftB") || stock.getMaxProgress() != 96) throw new AssertionError("Restart objective");
            if (items == 95 && !file.selfTeamData.isCompleted(stock) && !Files.exists(root.resolve("below")))
                Files.writeString(root.resolve("below"), "WeftB 95/96 incomplete");
            if (items == 96 && file.selfTeamData.isCompleted(stock) && Files.exists(root.resolve("below"))
                    && !Files.exists(root.resolve("above")))
                Files.writeString(root.resolve("above"), "WeftB 96/96 complete");
            return;
        }
        long made = file.selfTeamData.getProgress(output);
        if (Files.exists(root.resolve("leaving"))) {
            if (!Files.exists(root.resolve("split"))) return;
            var split = Files.readString(root.resolve("split")).split(" ");
            if (split.length != 2) return;
            String expected = firstTeam ? Files.readString(root.resolve("party")) : split[0];
            if (!file.selfTeamData.getTeamId().toString().equals(expected)) return;
            long target = firstTeam ? 5 : Long.parseLong(split[1]);
            long transferred = file.selfTeamData.getProgress(file.getTask(Loopback.MOVED));
            if (transferred > target) throw new AssertionError("Unexpected post-split credit");
            if (transferred == target && (firstTeam || items == 11) && !Files.exists(root.resolve(name + "-split"))) {
                Files.writeString(root.resolve(name + "-split"), name + " after leave transfers=" + transferred + " stock=" + items);
            }
            return;
        }
        if (Files.exists(root.resolve("joining"))) {
            if (!Files.exists(root.resolve("party"))) return;
            if (!file.selfTeamData.getTeamId().toString().equals(Files.readString(root.resolve("party")))) return;
            if (!paid && Files.exists(root.resolve("pay"))) {
                paid = true;
                mc.player.connection.sendCommand("questweft deliver 3");
                mc.player.connection.sendCommand("questweft deliver 3");
                mc.player.connection.sendCommand("weft_ack_pay");
            }
            if (!claimed && Files.exists(root.resolve("claim"))) {
                claimed = true;
                for (int i = 0; i < 2; i++)
                    dev.architectury.networking.NetworkManager.sendToServer(
                            new dev.ftb.mods.ftbquests.net.ClaimRewardMessage(Loopback.REWARD, false));
                mc.player.connection.sendCommand("weft_ack_claim");
            }
            long transferred = file.selfTeamData.getProgress(file.getTask(Loopback.MOVED));
            if (transferred > 3) throw new AssertionError("Duplicate party credit");
            if (transferred == 3 && !Files.exists(root.resolve(name + "-party"))) {
                Files.writeString(root.resolve(name + "-party"), name + " shared hopper transfers=" + transferred);
            }
            return;
        }
        if (!firstTeam && (items > 5 || made != 0)) throw new AssertionError("Other team's progress arrived");
        if (!firstTeam && "1".equals(System.getenv("QUESTWEFT_CAPTURE_HOVER")) && repair < 5) {
            var tooltip = new dev.ftb.mods.ftblibrary.util.TooltipList();
            long started = System.nanoTime();
            stock.addMouseOverText(tooltip, file.selfTeamData);
            hoverNanos += System.nanoTime() - started;
            hoverCalls++;
            String step = new String[]{"blocked", "link", "unloaded", "denied", "zero"}[repair];
            String expected = repair == 4 ? "Current 0 items · Target 64 items"
                    : net.minecraft.network.chat.Component.translatable("questweft.observe." + step).getString();
            var lines = tooltip.getLines().stream().map(net.minecraft.network.chat.Component::getString).toList();
            if (waitingSince == 0) waitingSince = System.nanoTime();
            if (System.nanoTime() - waitingSince > 75_000_000_000L)
                throw new AssertionError("Expected " + expected + " in " + lines);
            var rolling = new dev.ftb.mods.ftblibrary.util.TooltipList();
            file.getTask(0x71A014L).addMouseOverText(rolling, file.selfTeamData);
            var rates = rolling.getLines().stream().map(net.minecraft.network.chat.Component::getString).toList();
            String rateExpected = repair == 4 ? "Last 20 ticks: 0 / 50 items credited." : expected;
            if (!lines.contains(expected) || !rates.contains(rateExpected) || !capture(mc, stock, step)) return;
            if (repair < 4 && rates.size() != 1) throw new AssertionError("Unexpected rate details " + rates);
            System.out.println("QUESTWEFT_RATE_REPAIR " + step + " " + rates);
            if (repair < 4 && lines.size() != 1) throw new AssertionError("Unexpected details " + lines);
            System.out.println("QUESTWEFT_REPAIR " + step + " " + lines);
            Files.createFile(root.resolve(step));
            repair++;
            waitingSince = 0;
            if (repair == 5) System.out.println("QUESTWEFT_HOVER_COST client callbacks=" + hoverCalls + " totalNs=" + hoverNanos);
            return;
        }
        if (firstTeam ? items != (rejoin ? 19 : 37) || made != (rejoin ? 21 : 13) : items != 5 && items != 3) return;
        if (sent != items) {
            // Ask through the ordinary FTB tooltip, including on the non-operator client.
            var tooltip = new dev.ftb.mods.ftblibrary.util.TooltipList();
            stock.addMouseOverText(tooltip, file.selfTeamData);
            var lines = tooltip.getLines().stream().map(net.minecraft.network.chat.Component::getString).toList();
            String expected = "Current " + items + " items · Target " + stock.getMaxProgress() + " items";
            if (!lines.contains(expected)) {
                if (waitingSince == 0) waitingSince = System.nanoTime();
                if (System.nanoTime() - waitingSince > 45_000_000_000L)
                    throw new AssertionError("Missing team observation " + expected + " in " + lines);
                return;
            }
            var rolling = new dev.ftb.mods.ftblibrary.util.TooltipList();
            file.getTask(0x71A014L).addMouseOverText(rolling, file.selfTeamData);
            var rates = rolling.getLines().stream().map(net.minecraft.network.chat.Component::getString).toList();
            if (rates.stream().noneMatch(line -> line.startsWith("Last 20 ticks: ") && line.endsWith(" / 50 items credited."))) {
                if (waitingSince == 0) waitingSince = System.nanoTime();
                if (System.nanoTime() - waitingSince > 45_000_000_000L)
                    throw new AssertionError("Missing rolling objective " + rates);
                return;
            }
            if (!firstTeam && !rates.contains("Last 20 ticks: 0 / 50 items credited."))
                throw new AssertionError("Another team's rate leaked " + rates);
            if (!firstTeam && "1".equals(System.getenv("QUESTWEFT_CAPTURE_HOVER")) && !capture(mc, stock, Long.toString(items))) {
                if (waitingSince == 0) waitingSince = System.nanoTime();
                if (System.nanoTime() - waitingSince > 45_000_000_000L)
                    throw new AssertionError("Could not hover native task");
                return;
            }
            System.out.println("QUESTWEFT_RATE " + name + " " + rates);
            waitingSince = 0;
            System.out.println("QUESTWEFT_TOOLTIP " + name + " " + lines);
            sent = items;
            String row = name + " stock=" + items + " output=" + made + " rejoin=" + rejoin;
            System.out.println("QUESTWEFT_CLIENT " + row);
            Files.writeString(root.resolve(name + (rejoin ? "-back" : items == 3 ? "-after" : "-first")), row);
        }
        if (firstTeam && !rejoin && Files.exists(root.resolve("WeftB-first"))) {
            if (!Files.exists(root.resolve("WeftA-edit"))) {
                if (stock.getMaxProgress() != 64) throw new AssertionError("Invalid initial threshold");
                var group = new dev.ftb.mods.ftblibrary.config.ConfigGroup("ftbquests");
                var fields = stock.createSubGroup(group);
                stock.fillConfigGroup(fields);
                var value = fields.getValues().stream().filter(v -> v.getPath().endsWith(".threshold"))
                        .map(dev.ftb.mods.ftblibrary.config.LongConfig.class::cast).findFirst().orElseThrow();
                value.setCurrentValue(96L);
                group.save(true);
                dev.ftb.mods.ftbquests.net.EditObjectMessage.sendToServer(stock);
                Files.writeString(root.resolve("WeftA-edit"), "QUESTWEFT_EDITOR sent 96");
            }
            if (Files.exists(root.resolve("accepted"))) mc.stop();
        } else if (!firstTeam && stock.getMaxProgress() == 96 && !Files.exists(root.resolve("WeftB-edit"))) {
            Files.writeString(root.resolve("WeftB-edit"), "QUESTWEFT_EDITOR observer received 96");
        } else if (rejoin && !Files.exists(root.resolve("WeftA-reload"))) {
            if (stock.getMaxProgress() != 96) throw new AssertionError("Edit lost on reconnect");
            Files.writeString(root.resolve("WeftA-reload"), "QUESTWEFT_EDITOR reconnect received 96");
        }
    }
}
