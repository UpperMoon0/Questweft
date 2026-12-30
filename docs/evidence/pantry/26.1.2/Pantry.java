package local.pantry;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.nio.file.*;
@Mod(value="pantrycheck",dist=Dist.CLIENT)
@EventBusSubscriber(modid="pantrycheck",value=Dist.CLIENT)
public class Pantry {
    static final String[] ids=System.getProperty("pantry.ids").split(",");
    static int wait=80,i=0,step=0;
    static boolean pending;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) throws Exception {
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null || !ClientQuestFile.exists() || i>=ids.length || pending) return;
        var file=ClientQuestFile.getInstance();
        if(file.selfTeamData==null || wait-->0) return;
        var task=file.getTask(Long.parseLong(ids[i],16));
        if(task==null)throw new AssertionError("Missing "+ids[i]);
        switch(step) {
            case 0 -> {
                System.out.println("PANTRY_TASK "+ids[i]+" "+task.getClass().getName()+" "+task.getTitle().getString());
                var book=ClientQuestFile.openGui();
                book.selectChapter(task.getQuest().getChapter());
                wait=16;step++;
            }
            case 1 -> {
                task.onEditButtonClicked(()->{});
                wait=24;step++;
            }
            case 2 -> {
                System.out.println("PANTRY_SCREEN "+ids[i]+" "+mc.screen.getClass().getName());
                pending=true;
                Screenshot.grab(mc.gameDirectory, ids[i]+".png", mc.getMainRenderTarget(), 1, text -> {
                    System.out.println("PANTRY_CAPTURE "+text.getString());
                    pending=false;
                });
                step++;wait=5;
            }
            case 3 -> {
                mc.setScreen(null);
                wait=9;step=0;
                if(++i==ids.length) {
                    System.out.println("PANTRY_PASS "+i);
                    Files.writeString(Path.of("passed"),"captured "+i);
                }
            }
        }
    }
}
