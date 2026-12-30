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

    static Metric stock(String name) {
        switch (name) {
            case "questweft:items": return ITEMS;
            case "questweft:fluid": return FLUID;
            case "questweft:energy": return ENERGY;
            default: return null;
        }
    }

    Object identity(TileEntity tile) { return identity(tile, ""); }

    Object identity(TileEntity tile, String filter) {
        net.minecraft.util.EnumFacing face = Face.of(filter);
        switch (this) {
            case ITEMS:
                if (tile instanceof net.minecraft.tileentity.TileEntityLockableLoot
                        && ((net.minecraft.tileentity.TileEntityLockableLoot)tile).getLootTable() != null) return null;
                return tile instanceof net.minecraft.tileentity.TileEntityChest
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
        return read(tile, filter, identity(tile, filter));
    }

    // Measure the exact view whose backing will be checked. Relays may switch on every lookup.
    long read(TileEntity tile, String filter, Object view) {
        if (view == null) return -1;
        if (this != INFRASTRUCTURE) filter = Face.resource(filter);
        long total = 0;
        switch (this) {
            case ITEMS:
                Item requested = null;
                if (!filter.isEmpty()) {
                    if (!ITEM_ID.matcher(filter).matches()) return -1;
                    ResourceLocation id = new ResourceLocation(filter);
                    if ("minecraft:air".equals(filter) || !Item.REGISTRY.containsKey(id)) return -1;
                    requested = Item.REGISTRY.getObject(id);
                }
                IItemHandler items = tile instanceof net.minecraft.tileentity.TileEntityChest
                        ? ((net.minecraft.tileentity.TileEntityChest) tile).getSingleChestHandler()
                        : (IItemHandler) view;
                if (items == null) return -1;
                for (int i = 0; i < items.getSlots(); i++) {
                    ItemStack stack = items.getStackInSlot(i);
                    if (!stack.isEmpty() && (requested == null || requested == stack.getItem())) {
                        total += stack.getCount();
                    }
                }
                return total;
            case FLUID:
                IFluidHandler fluids = (IFluidHandler) view;
                if (fluids == null || (!filter.isEmpty() && !FluidRegistry.isFluidRegistered(filter))) return -1;
                for (IFluidTankProperties prop : fluids.getTankProperties()) {
                    FluidStack fluid = prop.getContents();
                    if (fluid != null && (filter.isEmpty() || filter.equals(fluid.getFluid().getName()))) total += fluid.amount;
                }
                return total;
            case ENERGY:
                IEnergyStorage energy = (IEnergyStorage) view;
                return energy == null || !filter.isEmpty() ? -1 : energy.getEnergyStored();
            default:
                return filter.isEmpty() || filter.equals(String.valueOf(tile.getBlockType().getRegistryName())) ? 1 : -1;
        }
    }
}
