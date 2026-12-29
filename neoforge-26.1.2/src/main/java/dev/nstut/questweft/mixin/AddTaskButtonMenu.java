package dev.nstut.questweft.mixin;

import dev.ftb.mods.ftblibrary.client.gui.widget.ContextMenuItem;
import dev.ftb.mods.ftbquests.client.gui.quests.AddTaskButton;
import dev.nstut.questweft.TaskMenus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import java.util.List;

@Mixin(value = AddTaskButton.class, remap = false)
abstract class AddTaskButtonMenu {
    @ModifyArg(method = "onClicked", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftblibrary/client/gui/widget/BaseScreen;openContextMenu(Ljava/util/List;)Ldev/ftb/mods/ftblibrary/client/gui/widget/ContextMenu;"))
    private List<ContextMenuItem> questweft$pages(List<ContextMenuItem> items) {
        return TaskMenus.group(items);
    }
}
