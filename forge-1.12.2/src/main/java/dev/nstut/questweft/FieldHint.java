package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.ConfigValueInstance;
import com.feed_the_beast.ftblib.lib.gui.GuiBase;
import com.feed_the_beast.ftblib.lib.gui.GuiWrapper;
import com.feed_the_beast.ftblib.lib.gui.TextBox;
import com.feed_the_beast.ftblib.lib.gui.Widget;
import com.feed_the_beast.ftblib.lib.gui.misc.GuiEditConfigValue;
import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

/** Explain native validation and preview game time without replacing its parser or callbacks. */
@Mod.EventBusSubscriber(modid = "questweft", value = Side.CLIENT)
public final class FieldHint {
    // FTBLib 5.4.7.2 does not expose the value instance of this modal.
    private static final Field INSTANCE = instanceField();

    private static Field instanceField() {
        try {
            Field f = GuiEditConfigValue.class.getDeclaredField("inst");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | SecurityException unavailable) {
            return null;
        }
    }

    static String message(GuiBase dialog) {
        if (!(dialog instanceof GuiEditConfigValue) || INSTANCE == null) return "";
        ConfigValueInstance field;
        try {
            field = (ConfigValueInstance)INSTANCE.get(dialog);
        } catch (IllegalAccessException unavailable) {
            return "";
        }
        MeasurementTask task = EditorDraft.find(field.getGroup());
        if (task == null && !EditorDraft.cancelled(field.getGroup())) return "";
        for (Widget widget : dialog.widgets) {
            if (!(widget instanceof TextBox)) continue;
            TextBox input = (TextBox)widget;
            if (task != null && "filter".equals(field.getId()))
                return EditorDraft.problem(task.getType().getRegistryName().toString(), input.getText());
            String time = TickHint.message(field.getId(), input.getText(), input.isTextValid());
            if (!time.isEmpty()) return input.isTextValid() ? "§b" + time : time;
            if (input.isTextValid()) return "";
            if ("threshold".equals(field.getId())) return "Use a whole number, 0 or more, without units";
        }
        return "";
    }

    @SubscribeEvent public static void draw(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!(event.getGui() instanceof GuiWrapper)) return;
        GuiBase gui = ((GuiWrapper)event.getGui()).getGui();
        String hint = message(gui);
        if (hint.isEmpty()) return;
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        font.drawStringWithShadow(hint, (event.getGui().width - font.getStringWidth(hint)) / 2f,
                gui.getY() - font.FONT_HEIGHT - 3, 0xff7777);
    }
}
