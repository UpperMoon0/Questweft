package dev.nstut.questweft;

import com.mojang.brigadier.context.CommandContext;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import static net.minecraft.commands.Commands.*;

@Mod("questweft")
public final class Questweft {
    static boolean deliver(net.minecraft.server.MinecraftServer server, net.minecraft.server.level.ServerPlayer player, java.util.UUID team, int amount) {
        if (amount < 1 || !player.isAlive() || player.isSpectator() || player.isCreative()) return false;
        net.minecraft.world.item.ItemStack held = player.getMainHandItem();
        if (held.isEmpty() || held.getCount() < amount) return false;
        net.minecraft.world.level.block.entity.BlockEntity terminal = Bindings.of(server).terminal(team);
        if (terminal == null) return false;
        net.minecraft.world.item.ItemStack offer = held.copy();
        offer.setCount(amount);
        return dev.nstut.questweft.api.Processing.surrender(terminal, "questweft:hand_in", new Object(), offer, () -> {
            if (player.getMainHandItem() != held || held.getCount() < amount) return false;
            held.shrink(amount);
            return true;
        });
    }
    public Questweft(IEventBus bus) {
        Linker.register(bus);
        bus.addListener(this::setup);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, Placements::placed);
        NeoForge.EVENT_BUS.addListener(Placements::loaded);
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, this::endTick);
    }

    private void endTick(ServerTickEvent.Post event) {
        Bindings.of(event.getServer()).releaseSamples();
    }

    private void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            NeoForge.EVENT_BUS.addListener((dev.ftb.mods.ftbteams.api.neoforge.FTBTeamsEvent.TeamDeleted deletion) -> {
                var teams = dev.ftb.mods.ftbteams.api.FTBTeamsAPI.api();
                if (teams.isManagerLoaded()) {
                    var server = teams.getManager().getServer();
                    if (server.isSameThread()) Bindings.of(server).bind(deletion.getEventData().team().getId(), null);
                }
            });
            CompoundTask.register();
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
                @SuppressWarnings("unchecked")
                var inventory = entity instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest
                        ? net.neoforged.neoforge.transfer.item.VanillaContainerWrapper.of(chest)
                        : (net.neoforged.neoforge.transfer.ResourceHandler<net.neoforged.neoforge.transfer.item.ItemResource>) view;
                if (inventory == null) return -1;
                var id = Identifier.tryParse(filter);
                if (!filter.isEmpty() && (id == null || !BuiltInRegistries.ITEM.containsKey(id))) return -1;
                var wanted = filter.isEmpty() ? null : BuiltInRegistries.ITEM.getValue(id);
                if (wanted == net.minecraft.world.item.Items.AIR) return -1;
                long amount = 0;
                for (int i = 0; i < inventory.size(); i++) {
                    var stack = inventory.getResource(i);
                    if (!stack.isEmpty() && (wanted == null || stack.getItem() == wanted))
                        amount += Math.min(Long.MAX_VALUE - amount, inventory.getAmountAsLong(i));
                }
                return amount;
            });
            Metrics.register("questweft:fluid", "minecraft:item/water_bucket", (StockProbe) (entity, filter, view) -> {
                filter = Face.resource(filter);
                @SuppressWarnings("unchecked")
                var tanks = (net.neoforged.neoforge.transfer.ResourceHandler<net.neoforged.neoforge.transfer.fluid.FluidResource>) view;
                if (tanks == null) return -1;
                var id = Identifier.tryParse(filter);
                if (!filter.isEmpty() && (id == null || !BuiltInRegistries.FLUID.containsKey(id))) return -1;
                var wanted = filter.isEmpty() ? null : BuiltInRegistries.FLUID.getValue(id);
                if (wanted == net.minecraft.world.level.material.Fluids.EMPTY) return -1;
                long amount = 0;
                for (int i = 0; i < tanks.size(); i++) {
                    var stack = tanks.getResource(i);
                    if (!stack.isEmpty() && (wanted == null || stack.getFluid() == wanted))
                        amount += Math.min(Long.MAX_VALUE - amount, tanks.getAmountAsLong(i));
                }
                return amount;
            });
            Metrics.register("questweft:energy", "minecraft:item/redstone", (StockProbe) (entity, filter, view) -> {
                filter = Face.resource(filter);
                var energy = (net.neoforged.neoforge.transfer.energy.EnergyHandler) view;
                return energy == null || !filter.isEmpty() ? -1 : energy.getAmountAsLong();
            });
            Metrics.register("questweft:infrastructure", "minecraft:block/furnace_front", (entity, filter) ->
                    filter.isEmpty() || BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).toString().equals(filter) ? 1 : -1);
        });
    }

    private void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(literal("questweft")
                .then(literal("deliver").then(argument("amount", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1)).executes(context -> {
                    var source = context.getSource();
                    var team = ServerQuestFile.getInstance().getTeamData(source.getPlayerOrException());
                    if (team.isEmpty()) return 0;
                    int amount = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "amount");
                    boolean paid = deliver(source.getServer(), source.getPlayerOrException(), team.get().getTeamId(), amount);
                    if (paid) source.sendSuccess(() -> Component.translatable("questweft.hand_in.paid", amount), false);
                    else source.sendFailure(Component.translatable("questweft.hand_in.refused"));
                    return paid ? 1 : 0;
                })))
                .then(literal("personal").then(argument("task", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .then(argument("amount", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1)).executes(context -> {
                    var source = context.getSource();
                    var team = ServerQuestFile.getInstance().getTeamData(source.getPlayerOrException());
                    if (team.isEmpty()) return 0;
                    java.util.function.BiConsumer<String, Object[]> line = (key, values) ->
                            source.sendSuccess(() -> Component.translatable("questweft.status." + key, values), false);
                    long id;
                    try { id = Long.parseUnsignedLong(context.getArgument("task", String.class), 16); }
                    catch (NumberFormatException ex) {
                        line.accept("missing", new Object[0]);
                        return 0;
                    }
                    Object task = ServerQuestFile.getInstance().getTask(id);
                    if (!(task instanceof ProcessingTask)) {
                        line.accept("missing", new Object[0]);
                        return 0;
                    }
                    ProcessingTask order = (ProcessingTask) task;
                    if (!order.payPersonal(team.get(), source.getServer(), source.getPlayerOrException(),
                            com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "amount"))) {
                        line.accept("refused", new Object[0]);
                        return 0;
                    }
                    order.personalStatus(source.getPlayerOrException(), line);
                    return 1;
                }))))
                .then(literal("status").then(argument("task", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(context -> {
                    var source = context.getSource();
                    var team = ServerQuestFile.getInstance().getTeamData(source.getPlayerOrException());
                    if (team.isEmpty()) return 0;
                    java.util.function.BiConsumer<String, Object[]> line = (key, values) ->
                            source.sendSuccess(() -> Component.translatable("questweft.status." + key, values), false);
                    long id;
                    try { id = Long.parseUnsignedLong(context.getArgument("task", String.class), 16); }
                    catch (NumberFormatException ex) {
                        line.accept("missing", new Object[0]);
                        return 0;
                    }
                    Object task = ServerQuestFile.getInstance().getTask(id);
                    if (!(task instanceof ProcessingTask)) {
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
                .then(literal("links").executes(context -> {
                    var source = context.getSource();
                    var team = ServerQuestFile.getInstance().getTeamData(source.getPlayerOrException());
                    if (team.isEmpty()) return 0;
                    source.sendSuccess(() -> Component.translatable("questweft.links"), false);
                    Bindings.of(source.getServer()).list(team.get().getTeamId(),
                            text -> source.sendSuccess(() -> Component.literal(text), false));
                    return 1;
                }))
                .then(literal("add").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(argument("player", EntityArgument.player()).then(argument("pos", BlockPosArgument.blockPos()).executes(context -> {
                            var source = context.getSource();
                            var entity = source.getLevel().getBlockEntity(BlockPosArgument.getLoadedBlockPos(context, "pos"));
                            var team = ServerQuestFile.getInstance().getTeamData(EntityArgument.getPlayer(context, "player"));
                            if (entity == null || team.isEmpty()) {
                                source.sendFailure(Component.translatable("questweft.invalid"));
                                return 0;
                            }
                            if (!Bindings.of(source.getServer()).add(team.get().getTeamId(), entity)) {
                                source.sendFailure(Component.translatable("questweft.add_failed"));
                                return 0;
                            }
                            source.sendSuccess(() -> Component.translatable("questweft.linked", entity.getBlockPos().toShortString()), true);
                            return 1;
                        }))))
                .then(literal("bind").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).then(argument("player", EntityArgument.player())
                        .then(argument("pos", BlockPosArgument.blockPos()).executes(context -> {
                            var level = context.getSource().getLevel();
                            var pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
                            BlockEntity entity = level.getBlockEntity(pos);
                            if (entity == null) {
                                context.getSource().sendFailure(Component.translatable("questweft.invalid"));
                                return 0;
                            }
                            return bind(context, entity);
                        }))))
                .then(literal("release").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).then(argument("pos", BlockPosArgument.blockPos()).executes(context -> {
                    var source = context.getSource();
                    var pos = BlockPosArgument.getBlockPos(context, "pos");
                    boolean released = Bindings.of(source.getServer()).release(source.getLevel().dimension(), pos);
                    source.sendSuccess(() -> Component.translatable(released ? "questweft.released" : "questweft.free",
                            pos.toShortString()), true);
                    return released ? 1 : 0;
                })))
                .then(literal("unbind").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).then(argument("player", EntityArgument.player())
                        .executes(context -> bind(context, null)))));
    }

    private int bind(CommandContext<CommandSourceStack> context, BlockEntity target)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = EntityArgument.getPlayer(context, "player");
        var team = ServerQuestFile.getInstance().getTeamData(player);
        if (team.isEmpty()) return 0;
        if (!Bindings.of(context.getSource().getServer()).bind(team.get().getTeamId(), target)) {
            context.getSource().sendFailure(Component.translatable("questweft.occupied"));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable(
                target == null ? "questweft.unbound" : "questweft.bound", player.getDisplayName()), true);
        return 1;
    }
}
