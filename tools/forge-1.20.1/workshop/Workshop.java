package example;

import dev.nstut.questweft.api.EditorRules;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

@Mod("weftworkshop")
public final class Workshop {
    public Workshop(FMLJavaModLoadingContext context) {
        context.getModEventBus().addListener(this::setup);
    }

    private void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            String key = "weftworkshop:occupied";
            Metrics.registerCondition(key, "minecraft:block/barrel_side",
                    entity -> entity instanceof BarrelBlockEntity barrel && !barrel.saveWithoutMetadata().contains("LootTable") ? barrel : null,
                    (entity, filter) -> !((BarrelBlockEntity) entity).isEmpty(),
                    new EditorRules.Rule(EditorRules.Kind.NONE, true, false, "questweft.editor.empty", id -> false));
            Metrics.present(key, new Metrics.Presentation(10, n -> Component.translatable("weftworkshop.filled", n)));
        });
    }
}
