package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.ui.ContextMenuItem;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Keep the original FTB callbacks, including the chapter placement coordinates. */
public final class TaskPages {
    private TaskPages() {}

    public static List<ContextMenuItem> fit(List<ContextMenuItem> entries) {
        // FTB Library 2001.2.13 creates unbounded columns for overflow. Stay in one column:
        // 12 px per button, 1 px gap, 6 px padding and room for the menu shadow.
        int rows = (Minecraft.getInstance().getWindow().getGuiScaledHeight() - 10) / 13;
        if (entries.size() <= rows) return entries;
        return page(entries, Math.max(1, rows - 2), 0);
    }

    private static List<ContextMenuItem> page(List<ContextMenuItem> entries, int size, int index) {
        int count = (entries.size() + size - 1) / size;
        List<ContextMenuItem> visible = new ArrayList<>(size + 2);
        if (index > 0) {
            visible.add(new ContextMenuItem(Component.translatable("questweft.task_menu.previous", index, count),
                    Icons.LEFT, b -> b.getGui().openContextMenu(page(entries, size, index - 1))));
        }
        visible.addAll(entries.subList(index * size, Math.min(entries.size(), (index + 1) * size)));
        if (index + 1 < count) {
            visible.add(new ContextMenuItem(Component.translatable("questweft.task_menu.next", index + 2, count),
                    Icons.RIGHT, b -> b.getGui().openContextMenu(page(entries, size, index + 1))));
        }
        return visible;
    }
}
