package example;

import dev.nstut.questweft.api.EditorRules;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

@Mod("weftworkshop")
public final class Workshop {
    public Workshop(IEventBus bus) {
        bus.addListener(this::setup);
    }

    private void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            String key = "weftworkshop:occupied";
            Metrics.registerCondition(key, "minecraft:block/barrel_side",
                    entity -> entity instanceof BarrelBlockEntity barrel && barrel.getLootTable() == null ? barrel : null,
                    (entity, filter) -> !((BarrelBlockEntity) entity).isEmpty(),
                    new EditorRules.Rule(EditorRules.Kind.NONE, true, false, "questweft.editor.empty", id -> false));
            Metrics.present(key, new Metrics.Presentation(10, n -> Component.translatable("weftworkshop.filled", n)));

            String slot = "weftworkshop:occupied_slot";
            Metrics.registerCondition(slot, "minecraft:block/barrel_top",
                    entity -> entity instanceof BarrelBlockEntity barrel && barrel.getLootTable() == null ? barrel : null,
                    (entity, filter) -> !((BarrelBlockEntity) entity).getItem(Integer.parseInt(filter) - 1).isEmpty(),
                    new EditorRules.Rule(EditorRules.Kind.TEXT, false, false, "weftworkshop.invalid_slot", id -> false));
            EditorRules.textSyntax(slot, value -> value.matches("[1-9]|1[0-9]|2[0-7]"));
            EditorRules.choices(slot, () -> {
                var options = new java.util.LinkedHashMap<String, Component>();
                for (int i = 1; i <= 27; i++)
                    options.put(Integer.toString(i), Component.translatable("weftworkshop.slot", i));
                return options;
            });
            Metrics.present(slot, new Metrics.Presentation(10, amount -> Component.translatable("weftworkshop.filled", amount)));
        });
    }
}
