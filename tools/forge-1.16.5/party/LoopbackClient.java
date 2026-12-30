package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.net.ClaimRewardMessage;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashSet;
import java.util.Set;
import static dev.nstut.questweft.Loopback.*;

@Mod.EventBusSubscriber(modid="questweft",value=Dist.CLIENT)
public final class LoopbackClient {
    static final String STAGE=System.getProperty("weft.client","");
    static final Set<String> sent=new HashSet<>();
    static void offer(String order,String key) {
        Minecraft mc=Minecraft.getInstance();
        String command="/questweft "+order+" "+id(key+"-"+mc.getUser().getName());
        mc.player.chat(command);
        mc.player.chat(command);
    }
    static void ack(String phase) {
        Minecraft.getInstance().player.chat("/party_seen "+phase);
    }
    static void claim() {
        for(int i=0;i<2;i++) new ClaimRewardMessage(REWARD,false).sendToServer();
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END || STAGE.isEmpty()) return;
        Minecraft mc=Minecraft.getInstance();
        boolean a=mc.getUser().getName().equals("WeftA");
        if(seen("stop-"+STAGE) || STAGE.equals("first") && a && seen("accepted")) {
            mc.stop();
            return;
        }
        ClientQuestFile file=ClientQuestFile.INSTANCE;
        if(mc.player==null || file==null || file.self==null || file.getTask(PERSONAL)==null || file.getReward(REWARD)==null) return;
        if(STAGE.equals("restart")) {
            if(seen("retrying") && file.self.isCompleted(file.getTask(SHARED)) && sent.add("retry")) {
                offer("personal 7BB011 1","new");
                offer("deliver 2","race");
                claim();
                ack("retry");
            }
            return;
        }
        if(STAGE.equals("first") && seen("joined") && sent.add("part")) {
            offer("personal 7BB011 "+(a?1:2),"part");
            if(!a) offer("deliver 1","order");
            ack("part");
        }
        if(!a && seen("gone") && sent.add("away")) {
            offer("personal 7BB011 1","balance");
            ack("away");
        }
        if(seen("resumed") && sent.add("race")) {
            if(a) {
                offer("personal 7BB011 1","part");
                offer("personal 7BB011 2","balance");
            }
            offer("deliver 2","race");
            ack("race");
        }
        if(seen("claimable") && file.self.isCompleted(file.getTask(SHARED)) && sent.add("claim")) {
            claim();
            ack("claim");
        }
    }
}
