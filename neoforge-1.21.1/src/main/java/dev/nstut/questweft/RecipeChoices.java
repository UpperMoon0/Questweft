package dev.nstut.questweft;

import java.util.Map;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesUpdatedEvent;

/** Mirror only recipe IDs supplied to this client. Never read integrated server state. */
@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
final class RecipeChoices {
    static Map<String, Component> labels = Map.of();

    @SubscribeEvent public static void recipes(RecipesUpdatedEvent event) {
        var options = new java.util.HashMap<String, Component>();
        for (var holder : event.getRecipeManager().getRecipes()) {
            var id = holder.id();
            options.put(id.toString(), Component.literal(id.getPath().replace('_', ' ')));
        }
        labels = Map.copyOf(options);
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        labels = Map.of();
    }
}
