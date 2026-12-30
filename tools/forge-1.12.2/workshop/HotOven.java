package example.bakery;

import com.feed_the_beast.ftbquests.quest.task.TaskType;
import dev.nstut.questweft.api.Metrics;
import dev.nstut.questweft.api.Objective;
import java.util.Collections;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Example of a provider compiled separately from the core module. */
@Mod.EventBusSubscriber(modid = "bakerytest")
public final class HotOven {
    private static final String ID = "bakerytest:smelting";

    @SubscribeEvent public static void register(RegistryEvent.Register<TaskType> event) {
        dev.nstut.questweft.api.Processing.register(event, "bakerytest:mix", "minecraft:items/sugar");
        Metrics.condition(event, ID, "minecraft:blocks/furnace_front_on",
                tile -> tile instanceof TileEntityFurnace,
                (tile, filter) -> {
                    TileEntityFurnace oven = (TileEntityFurnace)tile;
                    return oven.isBurning() && !oven.getStackInSlot(0).isEmpty()
                            && filter.equals(String.valueOf(oven.getStackInSlot(0).getItem().getRegistryName()));
                }, tile -> tile, Objective.Picker.TEXT);
        Objective.textFilter(ID, "minecraft:iron_ore"::equals, "Choose iron ore for the bakery oven");
        Objective.choices(ID, () -> Collections.singletonMap("minecraft:iron_ore",
                new TextComponentTranslation("tile.oreIron.name").getFormattedText()));
        Objective.presentation(ID, n -> new TextComponentTranslation("bakerytest.ovens", n).getFormattedText());
    }
}
