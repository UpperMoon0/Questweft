package dev.nstut.questweft;

import java.util.regex.Pattern;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.*;
import net.minecraftforge.fluids.capability.*;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

enum Metric {
    ITEMS("items", "items/iron_ingot"),
    FLUID("fluid", "items/bucket_water"),
    ENERGY("energy", "items/redstone_dust"),
    INFRASTRUCTURE("infrastructure", "blocks/furnace_front_off");

    private static final Pattern ITEM_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    final String key, icon;

    Metric(String key, String icon) { this.key = key; this.icon = icon; }

    Object identity(TileEntity tile) { return identity(tile, ""); }

    Object identity(TileEntity tile, String filter) {
        net.minecraft.util.EnumFacing face = Face.of(filter);
        switch (this) {
            case ITEMS: return tile instanceof net.minecraft.tileentity.TileEntityChest
                    ? tile : tile.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, face);
            case FLUID: return tile.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, face);
            case ENERGY: return tile.getCapability(CapabilityEnergy.ENERGY, face);
            default: return tile;
        }
    }

    static long inventory(Iterable<ItemStack> slots, String filter) {
        Item requested = null;
        if (!filter.isEmpty()) {
            if (!ITEM_ID.matcher(filter).matches()) return -1;
            ResourceLocation id = new ResourceLocation(filter);
            if ("minecraft:air".equals(filter) || !Item.REGISTRY.containsKey(id)) return -1;
            requested = Item.REGISTRY.getObject(id);
        }
        long total = 0;
        for (ItemStack stack : slots) {
            if (!stack.isEmpty() && (requested == null || requested == stack.getItem())) total += stack.getCount();
        }
        return total;
    }

    long read(TileEntity tile, String filter) {
        net.minecraft.util.EnumFacing face = Face.of(filter);
        if (this != INFRASTRUCTURE) filter = Face.resource(filter);
        long total = 0;
        switch (this) {
            case ITEMS:
                if (tile instanceof net.minecraft.tileentity.TileEntityLockableLoot
                        && ((net.minecraft.tileentity.TileEntityLockableLoot)tile).getLootTable() != null) return -1;
                Item requested = null;
                if (!filter.isEmpty()) {
                    if (!ITEM_ID.matcher(filter).matches()) return -1;
                    ResourceLocation id = new ResourceLocation(filter);
                    if ("minecraft:air".equals(filter) || !Item.REGISTRY.containsKey(id)) return -1;
                    requested = Item.REGISTRY.getObject(id);
                }
                IItemHandler items = tile instanceof net.minecraft.tileentity.TileEntityChest
                        ? ((net.minecraft.tileentity.TileEntityChest) tile).getSingleChestHandler()
                        : tile.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, face);
                if (items == null) return -1;
                for (int i = 0; i < items.getSlots(); i++) {
                    ItemStack stack = items.getStackInSlot(i);
                    if (!stack.isEmpty() && (requested == null || requested == stack.getItem())) {
                        total += stack.getCount();
                    }
                }
                return total;
            case FLUID:
                IFluidHandler fluids = tile.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, face);
                if (fluids == null || (!filter.isEmpty() && !FluidRegistry.isFluidRegistered(filter))) return -1;
                for (IFluidTankProperties prop : fluids.getTankProperties()) {
                    FluidStack fluid = prop.getContents();
                    if (fluid != null && (filter.isEmpty() || filter.equals(fluid.getFluid().getName()))) total += fluid.amount;
                }
                return total;
            case ENERGY:
                IEnergyStorage energy = tile.getCapability(CapabilityEnergy.ENERGY, face);
                return energy == null || !filter.isEmpty() ? -1 : energy.getEnergyStored();
            default:
                return filter.isEmpty() || filter.equals(String.valueOf(tile.getBlockType().getRegistryName())) ? 1 : -1;
        }
    }
}
