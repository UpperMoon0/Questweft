package dev.nstut.questweft;

import java.util.Map;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;

/** Mirror only recipe IDs supplied to this client. Never read integrated server state. */
@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
final class RecipeChoices {
    static Map<String, Component> labels = Map.of();

    @SubscribeEvent public static void recipes(RecipesReceivedEvent event) {
        var options = new java.util.HashMap<String, Component>();
        for (var holder : event.getRecipeMap().values()) {
            var id = holder.id().identifier();
            options.put(id.toString(), Component.literal(id.getPath().replace('_', ' ')));
        }
        labels = Map.copyOf(options);
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        labels = Map.of();
    }
}
