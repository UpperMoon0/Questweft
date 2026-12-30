package dev.nstut.questweft;

import net.minecraftforge.registries.ForgeRegistries;
import com.mojang.brigadier.context.CommandContext;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.command.*;
import java.util.UUID;
import net.minecraft.command.arguments.UUIDArgument;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.command.arguments.EntityArgument;
import net.minecraft.command.arguments.BlockPosArgument;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;

import static net.minecraft.command.Commands.*;

@Mod("questweft")
public final class Questweft {
    static boolean deliver(net.minecraft.server.MinecraftServer server, net.minecraft.entity.player.ServerPlayerEntity player, java.util.UUID team, int amount) {
        return deliver(server, player, team, amount, UUID.randomUUID());
    }

    static boolean deliver(net.minecraft.server.MinecraftServer server, net.minecraft.entity.player.ServerPlayerEntity player,
                           UUID team, int amount, UUID operation) {
        if (amount < 1 || !player.isAlive() || player.isSpectator() || player.isCreative()) return false;
        net.minecraft.item.ItemStack held = player.getMainHandItem();
        if (held.isEmpty() || held.getCount() < amount) return false;
        net.minecraft.tileentity.TileEntity terminal = Bindings.of(server).terminal(team);
        if (terminal == null) return false;
        net.minecraft.item.ItemStack offer = held.copy();
        offer.setCount(amount);
        return ProcessingTask.surrender(terminal, new ResourceLocation("questweft:hand_in"), operation, offer, () -> {
            if (player.getMainHandItem() != held || held.getCount() < amount) return false;
            held.shrink(amount);
            return true;
        }, player);
    }
    public Questweft() {
        Observation.register();
        IEventBus bus = net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus();
        Linker.register(bus);
        bus.addListener(this::setup);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, Placements::placed);
        MinecraftForge.EVENT_BUS.addListener(Placements::loaded);
        MinecraftForge.EVENT_BUS.addListener(HandIns::prepare);
        MinecraftForge.EVENT_BUS.addListener(this::commands);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, this::endTick);
    }

    private void endTick(ServerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        Bindings.of(net.minecraftforge.fml.server.ServerLifecycleHooks.getCurrentServer()).releaseSamples();
    }

    private void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            dev.ftb.mods.ftbteams.event.TeamEvent.DELETED.register(deletion -> {

                if (dev.ftb.mods.ftbteams.FTBTeamsAPI.isManagerLoaded()) {
                    net.minecraft.server.MinecraftServer server = net.minecraftforge.fml.server.ServerLifecycleHooks.getCurrentServer();
                    if (server.isSameThread()) Bindings.of(server).bind(deletion.getTeam().getId(), null);
                }
            });
            CompoundTask.register();
            dev.nstut.questweft.api.Processing.registerWithoutRecipe("questweft:chain_production", "minecraft:item/chain");
            dev.nstut.questweft.api.Processing.register("questweft:item_production", "minecraft:item/iron_ingot");
            dev.nstut.questweft.api.Processing.register("questweft:fluid_production", "minecraft:item/water_bucket");
            dev.nstut.questweft.api.Processing.register("questweft:energy_generation", "minecraft:item/redstone");
            dev.nstut.questweft.api.Processing.register("questweft:energy_consumption", "minecraft:item/coal");
            dev.nstut.questweft.api.Processing.register("questweft:item_throughput", "minecraft:item/hopper");
            dev.nstut.questweft.api.Processing.register("questweft:item_delivery", "minecraft:item/chest");
            dev.nstut.questweft.api.Processing.registerSurrender("questweft:hand_in", "minecraft:item/paper");
            dev.nstut.questweft.api.Processing.registerSurrender("questweft:personal_hand_in", "minecraft:item/paper");
            dev.nstut.questweft.api.Processing.register("questweft:efficiency", "minecraft:item/comparator");
            Metrics.register("questweft:items", "minecraft:item/iron_ingot", (StockProbe) (entity, filter, view) -> {
                filter = Face.resource(filter);
                net.minecraftforge.items.IItemHandler inventory = entity instanceof net.minecraft.tileentity.ChestTileEntity
                        ? new net.minecraftforge.items.wrapper.InvWrapper((net.minecraft.tileentity.ChestTileEntity)entity)
                        : (net.minecraftforge.items.IItemHandler) view;
                if (inventory == null) return -1;
                ResourceLocation id = ResourceLocation.tryParse(filter);
                if (!filter.isEmpty() && (id == null || !ForgeRegistries.ITEMS.containsKey(id))) return -1;
                net.minecraft.item.Item wanted = filter.isEmpty() ? null : Registry.ITEM.get(id);
                if (wanted == net.minecraft.item.Items.AIR) return -1;
                long amount = 0;
                for (int i = 0; i < inventory.getSlots(); i++) {
                    net.minecraft.item.ItemStack stack = inventory.getStackInSlot(i);
                    if (!stack.isEmpty() && (wanted == null || stack.getItem() == wanted))
                        amount += stack.getCount();
                }
                return amount;
            });
            Metrics.register("questweft:fluid", "minecraft:item/water_bucket", (StockProbe) (entity, filter, view) -> {
                filter = Face.resource(filter);
                net.minecraftforge.fluids.capability.IFluidHandler tanks = (net.minecraftforge.fluids.capability.IFluidHandler) view;
                if (tanks == null) return -1;
                ResourceLocation id = ResourceLocation.tryParse(filter);
                if (!filter.isEmpty() && (id == null || !ForgeRegistries.FLUIDS.containsKey(id))) return -1;
                net.minecraft.fluid.Fluid wanted = filter.isEmpty() ? null : Registry.FLUID.get(id);
                if (wanted == net.minecraft.fluid.Fluids.EMPTY) return -1;
                long amount = 0;
                for (int i = 0; i < tanks.getTanks(); i++) {
                    net.minecraftforge.fluids.FluidStack stack = tanks.getFluidInTank(i);
                    if (!stack.isEmpty() && (wanted == null || stack.getFluid() == wanted))
                        amount += stack.getAmount();
                }
                return amount;
            });
            Metrics.register("questweft:energy", "minecraft:item/redstone", (StockProbe) (entity, filter, view) -> {
                filter = Face.resource(filter);
                net.minecraftforge.energy.IEnergyStorage energy = (net.minecraftforge.energy.IEnergyStorage) view;
                return energy == null || !filter.isEmpty() ? -1 : energy.getEnergyStored();
            });
            Metrics.register("questweft:cooking", "minecraft:block/furnace_front_on", (entity, filter) -> {
                if (!(entity instanceof Cooking) || !filter.isEmpty() &&
                        !Registry.BLOCK.getKey(entity.getBlockState().getBlock()).toString().equals(filter)) return -1;
                return ((Cooking) entity).questweft$cooking(entity.getLevel().getServer().getTickCount()) ? 1 : 0;
            });
            Metrics.register("questweft:infrastructure", "minecraft:block/furnace_front", (entity, filter) ->
                    filter.isEmpty() || Registry.BLOCK.getKey(entity.getBlockState().getBlock()).toString().equals(filter) ? 1 : -1);
        });
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSource, Integer> offer(boolean personal) {
        return argument("amount", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                .executes(context -> pay(context, personal, UUID.randomUUID()))
                .then(argument("operation", UUIDArgument.uuid())
                        .executes(context -> pay(context, personal, UUIDArgument.getUuid(context, "operation"))));
    }

    private static int pay(CommandContext<CommandSource> context, boolean personal, UUID operation)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        CommandSource source = context.getSource();
        net.minecraft.entity.player.ServerPlayerEntity player = source.getPlayerOrException();
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        net.minecraft.entity.player.ServerPlayerEntity previous = file.currentPlayer;
        file.currentPlayer = player;
        try {
            return applyPayment(context, personal, operation, player);
        } finally {
            file.currentPlayer = previous;
        }
    }

    private static int applyPayment(CommandContext<CommandSource> context, boolean personal, UUID operation,
                                    net.minecraft.entity.player.ServerPlayerEntity player) {
        CommandSource source = context.getSource();
        dev.ftb.mods.ftbquests.quest.TeamData team = ServerQuestFile.INSTANCE.getData(player);
        if (team == null) return 0;
        int amount = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "amount");
        source.sendSuccess(new StringTextComponent("Hand-in " + operation), false);
        if (HandIns.resume(source.getServer(), player, team, operation)) {
            source.sendSuccess(new StringTextComponent("Existing operation. No new payment attempted."), false);
            return 0;
        }
        if (!personal) {
            boolean paid = deliver(source.getServer(), player, team.uuid, amount, operation);
            if (paid) source.sendSuccess(new TranslationTextComponent("questweft.hand_in.paid", amount), false);
            else source.sendFailure(new TranslationTextComponent("questweft.hand_in.refused"));
            return paid ? 1 : 0;
        }
        java.util.function.BiConsumer<String, Object[]> line = (key, values) ->
                source.sendSuccess(new TranslationTextComponent("questweft.status." + key, values), false);
        long id;
        try { id = Long.parseUnsignedLong(context.getArgument("task", String.class), 16); }
        catch (NumberFormatException ex) {
            line.accept("missing", new Object[0]);
            return 0;
        }
        Object task = ServerQuestFile.INSTANCE.getTask(id);
        if (!(task instanceof ProcessingTask)) {
            line.accept("missing", new Object[0]);
            return 0;
        }
        ProcessingTask order = (ProcessingTask) task;
        if (!order.payPersonal(team, source.getServer(), player, amount, operation)) {
            line.accept("refused", new Object[0]);
            return 0;
        }
        order.personalStatus(player, line);
        return 1;
    }

    private void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(literal("questweft")
                .then(literal("receipts").requires(source -> source.hasPermission(2))
                        .executes(context -> HandIns.receipts(context, null))
                        .then(literal("after").then(argument("cursor", UUIDArgument.uuid())
                                .executes(context -> HandIns.receipts(context, UUIDArgument.getUuid(context, "cursor")))))
                        .then(argument("operation", UUIDArgument.uuid())
                                .then(literal("settled").executes(context -> HandIns.resolve(context, true)))
                                .then(literal("void").executes(context -> HandIns.resolve(context, false)))))
                .then(literal("deliver").then(offer(false)))
                .then(literal("personal").then(argument("task", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .then(offer(true))))
                .then(literal("status").then(argument("task", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(context -> {
                    CommandSource source = context.getSource();
                    java.util.Optional<dev.ftb.mods.ftbquests.quest.TeamData> team = java.util.Optional.ofNullable(ServerQuestFile.INSTANCE.getData(source.getPlayerOrException()));
                    if (!team.isPresent()) return 0;
                    java.util.function.BiConsumer<String, Object[]> line = (key, values) ->
                            source.sendSuccess(new net.minecraft.util.text.TranslationTextComponent("questweft.status." + key, values), false);
                    long id;
                    try { id = Long.parseUnsignedLong(context.getArgument("task", String.class), 16); }
                    catch (NumberFormatException ex) {
                        line.accept("missing", new Object[0]);
                        return 0;
                    }
                    Object task = ServerQuestFile.INSTANCE.getTask(id);
                    if (!(task instanceof ProcessingTask) || source.getPlayerOrException().isSpectator()
                            || team.get().isLocked() || ((ProcessingTask) task).quest.chapter.alwaysInvisible
                            || !((ProcessingTask) task).quest.isVisible(team.get())
                            || !team.get().canStartTasks(((ProcessingTask) task).quest)) {
                        line.accept("missing", new Object[0]);
                        return 0;
                    }
                    if (((ProcessingTask) task).personal()) {
                        ((ProcessingTask) task).personalStatus(source.getPlayerOrException(), line);
                        return 1;
                    }
                    ((ProcessingTask) task).status(team.get(), source.getServer(), line);
                    return 1;
                })))
                .then(literal("primary").then(argument("pos", BlockPosArgument.blockPos()).executes(context -> {
                    CommandSource source = context.getSource();
                    net.minecraft.entity.player.ServerPlayerEntity player = source.getPlayerOrException();
                    dev.ftb.mods.ftbquests.quest.TeamData team = ServerQuestFile.INSTANCE.getData(player);
                    net.minecraft.util.math.BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
                    if (team == null || team.isLocked() || player.isSpectator() || !player.mayBuild()
                            || player.distanceToSqr(pos.getX()+0.5, pos.getY()+0.5, pos.getZ()+0.5) > 36
                            || !Bindings.of(source.getServer()).primary(team.uuid, source.getLevel().dimension(), pos, player)) {
                        source.sendFailure(new TranslationTextComponent("questweft.primary.denied"));
                        return 0;
                    }
                    source.sendSuccess(new TranslationTextComponent("questweft.primary", Linker.coordinates(pos)), false);
                    return 1;
                })))
                .then(literal("highlight").executes(context -> {
                    CommandSource source = context.getSource();
                    net.minecraft.entity.player.ServerPlayerEntity player = source.getPlayerOrException();
                    dev.ftb.mods.ftbquests.quest.TeamData team = ServerQuestFile.INSTANCE.getData(player);
                    if (team == null || team.isLocked()) return 0;
                    int count = Bindings.of(source.getServer()).highlight(team.uuid, player);
                    source.sendSuccess(new TranslationTextComponent("questweft.highlight", count), false);
                    return count;
                }))
                .then(literal("links").executes(context -> {
                    CommandSource source = context.getSource();
                    java.util.Optional<dev.ftb.mods.ftbquests.quest.TeamData> team = java.util.Optional.ofNullable(ServerQuestFile.INSTANCE.getData(source.getPlayerOrException()));
                    if (!team.isPresent()) return 0;
                    source.sendSuccess(new net.minecraft.util.text.TranslationTextComponent("questweft.links"), false);
                    Bindings.of(source.getServer()).list(team.get().uuid,
                            text -> source.sendSuccess(new net.minecraft.util.text.StringTextComponent(text), false));
                    return 1;
                }))
                .then(literal("add").requires(source -> source.hasPermission(2))
                        .then(argument("player", EntityArgument.player()).then(argument("pos", BlockPosArgument.blockPos()).executes(context -> {
                            CommandSource source = context.getSource();
                            net.minecraft.tileentity.TileEntity entity = source.getLevel().getBlockEntity(BlockPosArgument.getLoadedBlockPos(context, "pos"));
                            java.util.Optional<dev.ftb.mods.ftbquests.quest.TeamData> team = java.util.Optional.ofNullable(ServerQuestFile.INSTANCE.getData(EntityArgument.getPlayer(context, "player")));
                            if (entity == null || !team.isPresent()) {
                                source.sendFailure(new net.minecraft.util.text.TranslationTextComponent("questweft.invalid"));
                                return 0;
                            }
                            if (!Bindings.of(source.getServer()).add(team.get().uuid, entity)) {
                                source.sendFailure(new net.minecraft.util.text.TranslationTextComponent("questweft.add_failed"));
                                return 0;
                            }
                            source.sendSuccess(new net.minecraft.util.text.TranslationTextComponent("questweft.linked", Linker.coordinates(entity.getBlockPos())), true);
                            return 1;
                        }))))
                .then(literal("bind").requires(source -> source.hasPermission(2)).then(argument("player", EntityArgument.player())
                        .then(argument("pos", BlockPosArgument.blockPos()).executes(context -> {
                            net.minecraft.world.server.ServerWorld level = context.getSource().getLevel();
                            net.minecraft.util.math.BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
                            TileEntity entity = level.getBlockEntity(pos);
                            if (entity == null) {
                                context.getSource().sendFailure(new net.minecraft.util.text.TranslationTextComponent("questweft.invalid"));
                                return 0;
                            }
                            return bind(context, entity);
                        }))))
                .then(literal("release").requires(source -> source.hasPermission(2)).then(argument("pos", BlockPosArgument.blockPos()).executes(context -> {
                    CommandSource source = context.getSource();
                    net.minecraft.util.math.BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
                    boolean released = Bindings.of(source.getServer()).release(source.getLevel().dimension(), pos);
                    source.sendSuccess(new net.minecraft.util.text.TranslationTextComponent(released ? "questweft.released" : "questweft.free",
                            Linker.coordinates(pos)), true);
                    return released ? 1 : 0;
                })))
                .then(literal("unbind").requires(source -> source.hasPermission(2)).then(argument("player", EntityArgument.player())
                        .executes(context -> bind(context, null)))));
    }

    private int bind(CommandContext<CommandSource> context, TileEntity target)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        net.minecraft.entity.player.ServerPlayerEntity player = EntityArgument.getPlayer(context, "player");
        java.util.Optional<dev.ftb.mods.ftbquests.quest.TeamData> team = java.util.Optional.ofNullable(ServerQuestFile.INSTANCE.getData(player));
        if (!team.isPresent()) return 0;
        if (!Bindings.of(context.getSource().getServer()).bind(team.get().uuid, target)) {
            context.getSource().sendFailure(new net.minecraft.util.text.TranslationTextComponent("questweft.occupied"));
            return 0;
        }
        context.getSource().sendSuccess(new net.minecraft.util.text.TranslationTextComponent(
                target == null ? "questweft.unbound" : "questweft.bound", player.getDisplayName()), true);
        return 1;
    }
}
