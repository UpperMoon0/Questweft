package dev.nstut.questweft.mixin;

import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftbquests.gui.quests.AddTaskButton;
import dev.ftb.mods.ftbquests.gui.quests.QuestPanel;
import dev.ftb.mods.ftbquests.gui.quests.QuestScreen;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.nstut.questweft.TaskMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Limit the adaptation to the two 1605 task pickers. Leave other context menus alone.
@Mixin(value = QuestPanel.class, remap = false)
abstract class PlacementMenu {
    @Inject(method = "mousePressed", require = 0, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Ldev/ftb/mods/ftbquests/gui/quests/QuestScreen;openContextMenu(Ljava/util/List;)Ldev/ftb/mods/ftblibrary/ui/ContextMenu;"))
    private void questweft$fitPlacement(MouseButton button, CallbackInfoReturnable<Boolean> ci) {
        TaskMenu.fit(((QuestPanel) (Object) this).questScreen);
    }
}

@Mixin(value = AddTaskButton.class, remap = false)
abstract class ExistingQuestMenu {
    @Inject(method = "onClicked", require = 0, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Ldev/ftb/mods/ftblibrary/ui/BaseScreen;openContextMenu(Ljava/util/List;)Ldev/ftb/mods/ftblibrary/ui/ContextMenu;"))
    private void questweft$fitTasks(MouseButton button, CallbackInfo ci) {
        TaskMenu.fit(((AddTaskButton) (Object) this).getGui());
    }
}

@Mixin(value = QuestScreen.class, remap = false)
abstract class TaskMenuRefresh {
    // A resized book rebuilds its widget list without re-adding its previous menu.
    @Inject(method = "addWidgets", at = @At("HEAD"), require = 0)
    private void questweft$clearDetachedMenu(CallbackInfo ci) {
        QuestScreen book = (QuestScreen) (Object) this;
        if (book.contextMenu instanceof TaskMenu) book.openContextMenu((Panel) null);
    }
}
