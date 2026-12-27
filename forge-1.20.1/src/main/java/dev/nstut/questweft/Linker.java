package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import java.util.List;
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
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.registries.DeferredRegister;

final class Linker extends Item {
    private Linker(Properties properties) {
        super(properties);
    }

    static void register(IEventBus bus) {
        var items = DeferredRegister.create(net.minecraftforge.registries.ForgeRegistries.ITEMS, "questweft");
        var linker = items.register("linker", () -> new Linker(new Properties().stacksTo(1)));
        items.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) event.accept(linker.get());
        });
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("questweft.linker.tip").withStyle(ChatFormatting.GRAY));
    }

    // MinecraftForge calls this after interaction cancellation checks and before a machine opens its menu.
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (context.getHand() != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (context.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        if (!(context.getPlayer() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return InteractionResult.FAIL;
        }
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResult.CONSUME;
        var result = toggle(player, context);
        player.displayClientMessage(Component.translatable(result, context.getClickedPos().toShortString()), true);
        player.getCooldowns().addCooldown(this, 8);
        return InteractionResult.CONSUME;
    }

    private String toggle(ServerPlayer player, UseOnContext context) {
        var pos = context.getClickedPos();
        var level = player.serverLevel();
        var mode = player.gameMode.getGameModeForPlayer();
        if (level != context.getLevel() || !player.isAlive() || !player.mayBuild()
                || (mode != GameType.SURVIVAL && mode != GameType.CREATIVE)
                || !player.canReach(pos, 0) || !level.mayInteract(player, pos)
                || player.getMainHandItem().getItem() != this) return "questweft.denied";

        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        var target = chunk == null ? null : chunk.getBlockEntity(pos);
        if (target == null || target.isRemoved()) return "questweft.invalid";
        var file = ServerQuestFile.INSTANCE;
        if (file == null) return "questweft.denied";
        var team = java.util.Optional.ofNullable(file.getOrCreateTeamData(player));
        if (team.isEmpty() || team.get().isLocked()) return "questweft.denied";
        return Bindings.of(level.getServer()).toggle(team.get().getTeamId(), target, player.getUUID());
    }
}
