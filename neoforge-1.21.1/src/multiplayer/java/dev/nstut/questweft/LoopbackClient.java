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
