package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import java.util.List;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.ActionResultType;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.ItemUseContext;
import net.minecraft.world.GameType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.common.util.FakePlayer;

import net.minecraftforge.registries.DeferredRegister;

final class Linker extends Item {
    // Vector3i.toShortString is stripped from the 1.16.5 dedicated server.
    static String coordinates(net.minecraft.util.math.BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    private Linker(Properties properties) {
        super(properties);
    }

    static void register(IEventBus bus) {
        DeferredRegister<Item> items = DeferredRegister.create(net.minecraftforge.registries.ForgeRegistries.ITEMS, "questweft");
        net.minecraftforge.fml.RegistryObject<Item> linker = items.register("linker", () -> new Linker(new Properties().stacksTo(1).tab(ItemGroup.TAB_TOOLS)));
        items.register(bus);

    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.World level, List<ITextComponent> lines, ITooltipFlag flag) {
        lines.add(new net.minecraft.util.text.TranslationTextComponent("questweft.linker.tip").withStyle(TextFormatting.GRAY));
    }

    // MinecraftForge calls this after interaction cancellation checks and before a machine opens its menu.
    @Override
    public ActionResultType onItemUseFirst(ItemStack stack, ItemUseContext context) {
        if (context.getHand() != Hand.MAIN_HAND) return ActionResultType.PASS;
        if (context.getLevel().isClientSide()) return ActionResultType.SUCCESS;
        if (!(context.getPlayer() instanceof ServerPlayerEntity) || context.getPlayer() instanceof FakePlayer) {
            return ActionResultType.FAIL;
        }
        ServerPlayerEntity player = (ServerPlayerEntity)context.getPlayer();
        if (player.getCooldowns().isOnCooldown(this)) return ActionResultType.CONSUME;
        String result = toggle(player, context);
        player.displayClientMessage(new net.minecraft.util.text.TranslationTextComponent(result, coordinates(context.getClickedPos())), true);
        player.getCooldowns().addCooldown(this, 8);
        return ActionResultType.CONSUME;
    }

    private String toggle(ServerPlayerEntity player, ItemUseContext context) {
        net.minecraft.util.math.BlockPos pos = context.getClickedPos();
        net.minecraft.world.server.ServerWorld level = player.getLevel();
        GameType mode = player.gameMode.getGameModeForPlayer();
        if (level != context.getLevel() || !player.isAlive() || !player.mayBuild()
                || (mode != GameType.SURVIVAL && mode != GameType.CREATIVE)
                || player.distanceToSqr(pos.getX()+0.5, pos.getY()+0.5, pos.getZ()+0.5) > 36 || !level.mayInteract(player, pos)
                || player.getMainHandItem().getItem() != this) return "questweft.denied";

        net.minecraft.world.chunk.Chunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        net.minecraft.tileentity.TileEntity target = chunk == null ? null : chunk.getBlockEntity(pos);
        if (target == null || target.isRemoved()) return "questweft.invalid";
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (file == null) return "questweft.denied";
        java.util.Optional<dev.ftb.mods.ftbquests.quest.TeamData> team = java.util.Optional.ofNullable(file.getData(player));
        if (!team.isPresent() || team.get().isLocked()) return "questweft.denied";
        return Bindings.of(level.getServer()).toggle(team.get().uuid, target, player.getUUID());
    }
}
