package test.pantry;

import com.feed_the_beast.ftblib.lib.config.ConfigGroup;
import com.feed_the_beast.ftblib.lib.gui.misc.GuiEditConfig;
import com.feed_the_beast.ftbquests.client.ClientQuestFile;
import com.feed_the_beast.ftbquests.quest.*;
import com.feed_the_beast.ftbquests.quest.task.Task;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ScreenShotHelper;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import java.util.*;
import org.lwjgl.input.Mouse;

@Mod(modid="pantrycapture",version="1",clientSideOnly=true,acceptableRemoteVersions="*",dependencies="required-after:questweft")
@Mod.EventBusSubscriber(modid="pantrycapture",value=Side.CLIENT)
public class Pantry {
 static int tick;
 static List<Task> all=new ArrayList<>();
 @SubscribeEvent public static void run(TickEvent.ClientTickEvent e){
  if(e.phase!=TickEvent.Phase.END)return;
  Minecraft mc=Minecraft.getMinecraft();
  if(mc.player==null||!ClientQuestFile.existsWithTeam())return;
  ClientQuestFile f=ClientQuestFile.INSTANCE;
  if(++tick==15){
   System.out.println("PANTRY_READY "+mc.player.getName()+" "+mc.player.getUniqueID()+" chapters="+f.chapters.size()+" edit="+f.canEdit());
   for(Chapter c:f.chapters)for(Quest q:c.quests)for(Task t:q.tasks){
    NBTTagCompound n=new NBTTagCompound(); t.writeData(n);
    System.out.println("PANTRY_SYNC "+c.title+" "+t.getCodeString()+" "+t.getType().getRegistryName()+" "+n);
    all.add(t);
   }
   mc.gameSettings.pauseOnLostFocus=false;
   mc.gameSettings.guiScale=2;
  }
  if(tick<45)return;
  int i=(tick-45)/28;
  if(i>=all.size()){
   System.out.println("PANTRY_CAPTURED "+all.size());
   mc.shutdown();return;
  }
  Task t=all.get(i);
  if((tick-45)%28==0){
   ConfigGroup root=ConfigGroup.newGroup("ftbquests");
   t.getConfig(t.createSubGroup(root));
   GuiEditConfig g=new GuiEditConfig(root,(group,sender)->{throw new AssertionError("Unexpected write");});
   g.openGui();Mouse.setCursorPosition(5,5);
   System.out.println("PANTRY_NATIVE "+t.getCodeString()+" "+g.getTitle());
  }
  if((tick-45)%28==22){
   ScreenShotHelper.saveScreenshot(mc.gameDir,t.getCodeString()+".png",mc.displayWidth,mc.displayHeight,mc.getFramebuffer());
  }
 }
}
