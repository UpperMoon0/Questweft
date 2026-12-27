package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import java.util.function.Consumer;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Linker extends Item {
    private Linker(Properties properties) {
        super(properties);
    }

    static void register(IEventBus bus) {
        var items = DeferredRegister.createItems("questweft");
        var linker = items.registerItem("linker", Linker::new, props -> props.stacksTo(1));
        items.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) event.accept(linker.get());
        });
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("questweft.linker.tip").withStyle(ChatFormatting.GRAY));
    }

    // NeoForge calls this after interaction cancellation checks and before a machine opens its menu.
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (context.getHand() != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (context.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        if (!(context.getPlayer() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return InteractionResult.FAIL;
        }
        if (player.getCooldowns().isOnCooldown(stack)) return InteractionResult.CONSUME;
        var result = toggle(player, context);
        player.sendSystemMessage(Component.translatable(result, context.getClickedPos().toShortString()), true);
        player.getCooldowns().addCooldown(stack, 8);
        return InteractionResult.CONSUME;
    }

    private String toggle(ServerPlayer player, UseOnContext context) {
        var pos = context.getClickedPos();
        var level = player.level();
        var mode = player.gameMode.getGameModeForPlayer();
        if (level != context.getLevel() || !player.isAlive() || !player.mayBuild()
                || (mode != GameType.SURVIVAL && mode != GameType.CREATIVE)
                || !player.isWithinBlockInteractionRange(pos, 0) || !level.mayInteract(player, pos)
                || player.getMainHandItem().getItem() != this) return "questweft.denied";

        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        var target = chunk == null ? null : chunk.getBlockEntity(pos);
        if (target == null || target.isRemoved()) return "questweft.invalid";
        var file = ServerQuestFile.exists() ? ServerQuestFile.getInstance() : null;
        if (file == null) return "questweft.denied";
        var team = file.getTeamData(player);
        if (team.isEmpty() || team.get().isLocked()) return "questweft.denied";
        return Bindings.of(level.getServer()).toggle(team.get().getTeamId(), target, player.getUUID());
    }
}
