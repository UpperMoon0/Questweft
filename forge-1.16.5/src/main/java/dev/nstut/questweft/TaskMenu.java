package dev.nstut.questweft;

import com.mojang.blaze3d.matrix.MatrixStack;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.ui.BaseScreen;
import dev.ftb.mods.ftblibrary.ui.ContextMenu;
import dev.ftb.mods.ftblibrary.ui.Theme;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;

/** Keep FTB's original task items, including other providers and the captured grid position. */
public final class TaskMenu extends ContextMenu {
    private TaskMenu(BaseScreen screen, ContextMenu original) {
        super(screen, original.items);
        contentHeightExtra = 6; // FTB's content span excludes the two three-pixel insets.
        setScrollStep(39);
    }

    public static void fit(BaseScreen screen) {
        if (screen.contextMenu == null || screen.contextMenu.getClass() != ContextMenu.class) return;
        ContextMenu original = (ContextMenu) screen.contextMenu;
        int h = screen.getScreen().getGuiScaledHeight();
        if (original.height <= TaskMenuBounds.height(original.height, h)) return;
        int w = screen.getScreen().getGuiScaledWidth();
        int x = original.getX();
        TaskMenu menu = new TaskMenu(screen, original);
        screen.openContextMenu(menu);
        menu.setPos(TaskMenuBounds.start(x, menu.width, w) - screen.getX(),
                TaskMenuBounds.start(0, menu.height, h) - screen.getY());
    }

    @Override public void alignWidgets() {
        super.alignWidgets();
        int screenWidth = getScreen().getGuiScaledWidth();
        setHeight(TaskMenuBounds.height(height, getScreen().getGuiScaledHeight()));
        setWidth(Math.min(screenWidth, width + 5));
        setScrollY(Math.max(0, Math.min(getScrollY(), getContentHeight() - height)));
    }

    @Override public boolean mousePressed(MouseButton button) {
        // A track click should scroll, never select a task or fall through to the quest tree.
        if (isMouseOver() && getMouseX() >= getX() + width - 5) {
            if (button == MouseButton.LEFT) {
                int content = getContentHeight();
                int thumb = TaskMenuBounds.thumb(height, content);
                double position = (getMouseY() - getY() - thumb / 2.0) / Math.max(1, height - thumb);
                setScrollY(Math.max(0, Math.min(1, position)) * Math.max(0, content - height));
            }
        } else {
            super.mousePressed(button);
        }
        return true;
    }

    @Override public boolean mouseScrolled(double delta) {
        // Consume the wheel at both ends too, so it cannot zoom the quest tree underneath.
        return super.mouseScrolled(delta) || isMouseOver();
    }

    @Override public void drawBackground(MatrixStack stack, Theme theme, int x, int y, int w, int h) {
        super.drawBackground(stack, theme, x, y, w, h);
        int content = getContentHeight();
        if (content <= h) return;
        int thumb = TaskMenuBounds.thumb(h, content);
        int offset = TaskMenuBounds.offset(h, content, thumb, getScrollY());
        Color4I.rgba(0, 0, 0, 100).draw(stack, x + w - 5, y, 3, h);
        Color4I.rgb(175, 201, 238).draw(stack, x + w - 5, y + offset, 3, thumb);
    }
}
