package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.gui.ContextMenu;
import com.feed_the_beast.ftblib.lib.gui.GuiWrapper;
import com.feed_the_beast.ftblib.lib.gui.misc.GuiEditConfig;
import com.feed_the_beast.ftblib.lib.util.misc.MouseButton;
import com.feed_the_beast.ftbquests.gui.tree.GuiQuestTree;
import com.feed_the_beast.ftbquests.gui.tree.PanelQuests;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import net.minecraft.client.Minecraft;

/** Exercise PanelQuests' native new-quest menu and the registered task creation callback. */
final class AuthorClicks {
    private static boolean hovered(GuiQuestTree tree, ContextMenu.CButton button) {
        tree.contextMenu.setOffset(true);
        try { return button.isMouseOver(); }
        finally { tree.contextMenu.setOffset(false); }
    }

    static void open(GuiQuestTree tree, String taskKey, int index) throws Exception {
        Minecraft mc = Minecraft.getMinecraft();
        if (((GuiWrapper) mc.currentScreen).getGui() != tree || tree.selectedChapter == null
                || !tree.file.canEdit()) throw new AssertionError("Expected editable chapter");
        tree.closeQuest();
        tree.updateGui(0, 0, 0);
        PanelQuests panel = tree.questPanel;
        int target = (index - 2) * 2;
        panel.scrollTo(target, 0);
        tree.updateGui(panel.getX() + panel.width / 2, panel.getY() + panel.height / 2, 0);
        // FTB snaps the hovered grid position during draw, not updateGui.
        panel.draw(tree.getTheme(), panel.getX(), panel.getY(), panel.width, panel.height);
        if (!panel.isMouseOver() || panel.questX != target || panel.questY != 0)
            throw new AssertionError("Expected grid " + target + ",0 got " + panel.questX + "," + panel.questY);
        if (!tree.mousePressed(MouseButton.RIGHT)) throw new AssertionError("Chapter click missed");
        tree.mouseReleased(MouseButton.RIGHT);
        if (!(tree.contextMenu instanceof ContextMenu)) throw new AssertionError("No task menu");

    }

    static void choose(GuiQuestTree tree, String taskKey, int index) throws Exception {
        Minecraft mc = Minecraft.getMinecraft();
        int target = (index - 2) * 2;
        // PanelQuests creates one button per registry entry in iteration order. Verify
        // both the row and title so duplicate translated names cannot pick another mod.
        int row = 0;
        for (TaskType type : TaskType.getRegistry()) {
            if (taskKey.equals(type.getRegistryName().toString())) {
                ContextMenu.CButton button = (ContextMenu.CButton) tree.contextMenu.widgets.get(row);
                int x = button.getX() + button.width / 2;
                int y = button.getY() + button.height / 2;
                int wheel = 0;
                int bottom = tree.contextMenu.getY() + tree.contextMenu.height;
                tree.updateGui(x, tree.contextMenu.getY() + 12, 0);
                while (y >= bottom - 2 && wheel++ < 300) {
                    if (!tree.mouseScrolled(-1)) throw new AssertionError("Menu wheel ignored");
                    y = button.getY() + button.height / 2 - (int)tree.contextMenu.getScrollY();
                }
                System.out.println("AUTHOR_WHEEL steps=" + wheel + " height=" + tree.contextMenu.height);
                tree.updateGui(x, y, 0);
                if (!type.getDisplayName().equals(button.getTitle()) || !hovered(tree, button)
                        || x < 0 || y < 0 || x >= mc.currentScreen.width || y >= mc.currentScreen.height)
                    throw new AssertionError("Menu row " + row + " unavailable for " + taskKey + " at " + x + "," + y);
                if (!tree.mousePressed(MouseButton.LEFT)) throw new AssertionError("Task click missed");
                tree.mouseReleased(MouseButton.LEFT);
                if (!(((GuiWrapper) mc.currentScreen).getGui() instanceof GuiEditConfig))
                    throw new AssertionError("No creation dialog for " + taskKey);
                System.out.println("AUTHOR_MENU " + taskKey + " grid=" + target + ",0 row=" + row + " click=" + x + "," + y);
                return;
            }
            row++;
        }
        throw new AssertionError("Unregistered task " + taskKey);
    }
}
