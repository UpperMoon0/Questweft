package dev.nstut.questweft.mixin;

import dev.ftb.mods.ftblibrary.ui.ContextMenuItem;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestPanel;
import dev.nstut.questweft.TaskPages;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.List;

@Mixin(value = QuestPanel.class, remap = false)
public abstract class TaskMenu {
    @ModifyArg(method = "mousePressed", index = 0, at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/client/gui/quests/QuestScreen;openContextMenu(Ljava/util/List;)Ldev/ftb/mods/ftblibrary/ui/ContextMenu;"))
    private List<ContextMenuItem> questweft$fit(List<ContextMenuItem> entries) {
        return TaskPages.fit(entries);
    }
}
