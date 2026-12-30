package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.gui.ContextMenu;
import com.feed_the_beast.ftblib.lib.gui.GuiBase;
import com.feed_the_beast.ftblib.lib.gui.GuiWrapper;
import com.feed_the_beast.ftblib.lib.gui.Panel;
import com.feed_the_beast.ftbquests.gui.tree.GuiQuestTree;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

/** FTBLib positions a long menu above the screen. Give its native wheel handler a viewport. */
@Mod.EventBusSubscriber(modid = "questweft", value = Side.CLIENT)
public final class TaskMenu {
    @SubscribeEvent public static void fit(GuiScreenEvent.DrawScreenEvent.Pre event) {
        if (!(event.getGui() instanceof GuiWrapper)) return;
        GuiBase gui = ((GuiWrapper)event.getGui()).getGui();
        if (!(gui instanceof GuiQuestTree)) return;
        Panel menu = gui.contextMenu;
        int height = event.getGui().height - 8;
        if (!(menu instanceof ContextMenu) || height < 24 || menu.height <= height) return;
        menu.setY(4 - gui.getY());
        menu.setHeight(height);
        menu.contentHeightExtra = 6;
    }
}
