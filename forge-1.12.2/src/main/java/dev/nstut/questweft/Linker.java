package dev.nstut.questweft;

import com.feed_the_beast.ftbquests.quest.QuestData;
import com.feed_the_beast.ftbquests.quest.ServerQuestFile;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

@Mod.EventBusSubscriber(modid = "questweft")
public final class Linker extends Item {
    static final Linker INSTANCE = new Linker();

    private Linker() {
        setRegistryName("questweft", "linker");
        setTranslationKey("questweft.linker");
        setMaxStackSize(1);
        setCreativeTab(CreativeTabs.TOOLS);
    }

    @SubscribeEvent
    public static void register(RegistryEvent.Register<Item> event) {
        event.getRegistry().register(INSTANCE);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void placed(BlockEvent.EntityPlaceEvent event) {
        World world = event.getWorld();
        if (world.isRemote || !world.isBlockLoaded(event.getPos(), false)) return;
        // Wrench rotations are also reported as placement events.
        if (event.getBlockSnapshot().getReplacedBlock().getBlock() == world.getBlockState(event.getPos()).getBlock()) return;
        TileEntity tile = world.getTileEntity(event.getPos());
        if (tile == null) return;
        Bindings.of(world.getMinecraftServer()).release(world.provider.getDimension(), event.getPos());
        if (event.getEntity() instanceof EntityPlayerMP && !(event.getEntity() instanceof FakePlayer)) {
            tile.getTileData().setUniqueId("questweft_placer", event.getEntity().getUniqueID());
            if (ServerQuestFile.INSTANCE != null) {
                QuestData data = ServerQuestFile.INSTANCE.getData((EntityPlayerMP) event.getEntity());
                if (data != null) Placements.record(tile, data);
            }
            tile.markDirty();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void removed(BlockEvent.BreakEvent event) {
        World world = event.getWorld();
        if (!world.isRemote && event.getState().getBlock().hasTileEntity(event.getState())) {
            Bindings.of(world.getMinecraftServer()).release(world.provider.getDimension(), event.getPos());
        }
    }

    @Override public EnumActionResult onItemUseFirst(EntityPlayer player, World world, BlockPos pos, EnumFacing side,
                                                  float x, float y, float z, EnumHand hand) {
        if (hand != EnumHand.MAIN_HAND) return EnumActionResult.PASS;
        if (world.isRemote) return EnumActionResult.SUCCESS;
        if (!(player instanceof EntityPlayerMP) || player instanceof FakePlayer || player.world != world ||
                !player.isEntityAlive() || player.isSpectator() || !player.capabilities.allowEdit ||
                player.getHeldItemMainhand().getItem() != this || player.getDistanceSqToCenter(pos) > 36 ||
                !world.isBlockLoaded(pos, false) || !world.isBlockModifiable(player, pos) ||
                !player.canPlayerEdit(pos.offset(side), side, player.getHeldItemMainhand())) return EnumActionResult.FAIL;
        if (player.getCooldownTracker().hasCooldown(this)) return EnumActionResult.SUCCESS;
        QuestData data = ServerQuestFile.INSTANCE == null ? null : ServerQuestFile.INSTANCE.getData(player);
        TileEntity tile = world.getTileEntity(pos);
        String result = data == null ? "questweft.denied" : tile == null || tile.isInvalid() ? "questweft.invalid"
                : Bindings.of(player.getServer()).toggle(data, tile, player.getUniqueID());
        player.sendStatusMessage(new TextComponentTranslation(result), true);
        player.getCooldownTracker().setCooldown(this, 8);
        return EnumActionResult.SUCCESS;
    }
}
