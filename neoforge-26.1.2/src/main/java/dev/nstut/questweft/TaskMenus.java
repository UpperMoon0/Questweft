package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.client.gui.widget.ContextMenuItem;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** FTB fills columns until the task menu is wider than the window. Keep the
 * original callbacks (including the chapter position) on single-column pages. */
public final class TaskMenus {
    private static final int SIZE = 12;

    public static List<ContextMenuItem> group(List<ContextMenuItem> items) {
        var groups = new LinkedHashMap<String, List<ContextMenuItem>>();
        int i = 0;
        for (var type : TaskTypes.TYPES.values()) {
            if (i >= items.size() || !items.get(i).getTitle().equals(type.getDisplayName())) return items;
            var row = items.get(i++);
            var key = type.getTypeId();
            if (key.toString().equals("questweft:unavailable")) continue;
            groups.computeIfAbsent(key.getNamespace(), ignored -> new ArrayList<>()).add(row);
        }
        var root = new ArrayList<ContextMenuItem>();
        groups.forEach((namespace, rows) -> {
            var title = Component.translatableWithFallback("questweft.menu." + namespace, namespace);
            root.add(new ContextMenuItem(title, rows.getFirst().getIcon(),
                    b -> b.getGui().openContextMenu(page(rows, 0, root))));
        });
        root.addAll(items.subList(i, items.size())); // image and clipboard actions
        return page(root, 0, null);
    }

    private static List<ContextMenuItem> page(List<ContextMenuItem> rows, int start, List<ContextMenuItem> root) {
        int end = Math.min(rows.size(), start + SIZE);
        var result = new ArrayList<>(rows.subList(start, end));
        if (start > 0) result.add(new ContextMenuItem(Component.translatable("book.page_button.previous"), Icons.LEFT,
                b -> b.getGui().openContextMenu(page(rows, start - SIZE, root))));
        if (end < rows.size()) result.add(new ContextMenuItem(Component.translatable("book.page_button.next"), Icons.RIGHT,
                b -> b.getGui().openContextMenu(page(rows, end, root))));
        if (root != null) result.add(new ContextMenuItem(Component.translatable("gui.back"), Icons.BACK,
                b -> b.getGui().openContextMenu(page(root, 0, null))));
        return result;
    }
}
