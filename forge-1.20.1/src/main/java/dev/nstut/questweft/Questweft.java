package dev.nstut.questweft;

import com.mojang.brigadier.context.CommandContext;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.UuidArgument;
import java.util.UUID;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;

import static net.minecraft.commands.Commands.*;

@Mod("questweft")
public final class Questweft {
    static boolean deliver(net.minecraft.server.MinecraftServer server, net.minecraft.server.level.ServerPlayer player, UUID team, int amount, UUID operation) {
        if (amount < 1 || !player.isAlive() || player.isSpectator() || player.isCreative()) return false;
        net.minecraft.world.item.ItemStack held = player.getMainHandItem();
        if (held.isEmpty() || held.getCount() < amount) return false;
        net.minecraft.world.level.block.entity.BlockEntity terminal = Bindings.of(server).terminal(team);
        if (terminal == null) return false;
        net.minecraft.world.item.ItemStack offer = held.copy();
        offer.setCount(amount);
        return ProcessingTask.surrender(terminal, ResourceLocation.parse("questweft:hand_in"), operation, offer, () -> {
            if (player.getMainHandItem() != held || held.getCount() < amount) return false;
            held.shrink(amount);
            return true;
        }, player);
    }
    public Questweft(FMLJavaModLoadingContext context) {
        IEventBus bus = context.getModEventBus();
        Linker.register(bus);
        Observation.register();
        bus.addListener(this::setup);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, Placements::placed);
        MinecraftForge.EVENT_BUS.addListener(Placements::loaded);
        MinecraftForge.EVENT_BUS.addListener(this::commands);
        MinecraftForge.EVENT_BUS.addListener(HandIns::prepare);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, this::endTick);
    }

    private void endTick(ServerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        Bindings.of(event.getServer()).releaseSamples();
    }

    private void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            if (net.minecraftforge.fml.ModList.get().isLoaded("ftbchunks")) Claims.listen();
            dev.ftb.mods.ftbteams.api.event.TeamEvent.DELETED.register(deletion -> {
                var teams = dev.ftb.mods.ftbteams.api.FTBTeamsAPI.api();
                if (teams.isManagerLoaded()) {
                    var server = teams.getManager().getServer();
                    if (server.isSameThread()) Bindings.of(server).bind(deletion.getTeam().getId(), null);
                }
            });
            CompoundTask.register();
            dev.nstut.questweft.api.Processing.registerResource("questweft:item_production", "minecraft:item/iron_ingot");
            dev.nstut.questweft.api.Processing.registerResource("questweft:fluid_production", "minecraft:item/water_bucket");
            dev.nstut.questweft.api.Processing.registerResource("questweft:energy_generation", "minecraft:item/redstone");
            dev.nstut.questweft.api.Processing.registerResource("questweft:energy_consumption", "minecraft:item/coal");
            dev.nstut.questweft.api.Processing.registerResource("questweft:item_throughput", "minecraft:item/hopper");
            dev.nstut.questweft.api.Processing.registerResource("questweft:item_delivery", "minecraft:item/chest");
            dev.nstut.questweft.api.Processing.registerSurrender("questweft:hand_in", "minecraft:item/paper");
            dev.nstut.questweft.api.Processing.registerSurrender("questweft:personal_hand_in", "minecraft:item/paper");
            dev.nstut.questweft.api.Processing.registerResource("questweft:efficiency", "minecraft:item/comparator");
            dev.nstut.questweft.api.Processing.registerResource("questweft:ingredient_consumed", "minecraft:item/raw_iron");
            Metrics.registerCondition("questweft:furnace_lit", "minecraft:block/furnace_front_on",
                    entity -> entity instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity
                            && entity.getBlockState().hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)
                            ? entity : null,
                    (entity, ignored) -> entity.getBlockState().getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT),
                    new dev.nstut.questweft.api.EditorRules.Rule(dev.nstut.questweft.api.EditorRules.Kind.NONE,
                            true, false, "questweft.editor.empty", id -> false));
            Metrics.present("questweft:furnace_lit", new Metrics.Presentation(5,
                    n -> Component.translatable("questweft.lit", n)));
            Metrics.register("questweft:items", "minecraft:item/iron_ingot", (StockProbe) (entity, filter, view) -> {
                filter = Face.resource(filter);
                var inventory = entity instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest
                        ? new net.minecraftforge.items.wrapper.InvWrapper(chest)
                        : (net.minecraftforge.items.IItemHandler) view;
                if (inventory == null) return -1;
                var id = ResourceLocation.tryParse(filter);
                if (!filter.isEmpty() && (id == null || !BuiltInRegistries.ITEM.containsKey(id))) return -1;
                var wanted = filter.isEmpty() ? null : BuiltInRegistries.ITEM.get(id);
                if (wanted == net.minecraft.world.item.Items.AIR) return -1;
                long amount = 0;
                for (int i = 0; i < inventory.getSlots(); i++) {
                    var stack = inventory.getStackInSlot(i);
                    if (!stack.isEmpty() && (wanted == null || stack.getItem() == wanted))
                        amount += stack.getCount();
                }
                return amount;
            });
            Metrics.register("questweft:fluid", "minecraft:item/water_bucket", (StockProbe) (entity, filter, view) -> {
                filter = Face.resource(filter);
                var tanks = (net.minecraftforge.fluids.capability.IFluidHandler) view;
                if (tanks == null) return -1;
                var id = ResourceLocation.tryParse(filter);
                if (!filter.isEmpty() && (id == null || !BuiltInRegistries.FLUID.containsKey(id))) return -1;
                var wanted = filter.isEmpty() ? null : BuiltInRegistries.FLUID.get(id);
                if (wanted == net.minecraft.world.level.material.Fluids.EMPTY) return -1;
                long amount = 0;
                for (int i = 0; i < tanks.getTanks(); i++) {
                    var stack = tanks.getFluidInTank(i);
                    if (!stack.isEmpty() && (wanted == null || stack.getFluid() == wanted))
                        amount += stack.getAmount();
                }
                return amount;
            });
            Metrics.register("questweft:energy", "minecraft:item/redstone", (StockProbe) (entity, filter, view) -> {
                filter = Face.resource(filter);
                var energy = (net.minecraftforge.energy.IEnergyStorage) view;
                return energy == null || !filter.isEmpty() ? -1 : energy.getEnergyStored();
            });
            Metrics.register("questweft:infrastructure", "minecraft:block/furnace_front", (entity, filter) ->
                    filter.isEmpty() || BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).toString().equals(filter) ? 1 : -1);
        });
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Integer> offer(boolean personal) {
        return argument("amount", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                .executes(context -> pay(context, personal, UUID.randomUUID()))
                .then(argument("operation", UuidArgument.uuid())
                        .executes(context -> pay(context, personal, UuidArgument.getUuid(context, "operation"))));
    }

    private static int pay(CommandContext<CommandSourceStack> context, boolean personal, UUID operation)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var source = context.getSource();
        var player = source.getPlayerOrException();
        int[] result = {0};
        ServerQuestFile.INSTANCE.withPlayerContext(player, () ->
                result[0] = applyPayment(context, personal, operation, player));
        return result[0];
    }

    private static int applyPayment(CommandContext<CommandSourceStack> context, boolean personal, UUID operation,
                                    net.minecraft.server.level.ServerPlayer player) {
        var source = context.getSource();
        var team = java.util.Optional.ofNullable(ServerQuestFile.INSTANCE.getOrCreateTeamData(player));
        if (team.isEmpty()) return 0;
        int amount = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "amount");
        source.sendSuccess(() -> Component.literal("Hand-in " + operation), false);
        if (HandIns.resume(source.getServer(), player, team.get(), operation)) {
            source.sendSuccess(() -> Component.literal("Existing operation. No new payment attempted."), false);
            return 0;
        }
        if (!personal) {
            boolean paid = deliver(source.getServer(), player, team.get().getTeamId(), amount, operation);
            if (paid) source.sendSuccess(() -> Component.translatable("questweft.hand_in.paid", amount), false);
            else source.sendFailure(Component.translatable("questweft.hand_in.refused"));
            return paid ? 1 : 0;
        }
        java.util.function.BiConsumer<String, Object[]> line = (key, values) ->
                source.sendSuccess(() -> Component.translatable("questweft.status." + key, values), false);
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
        if (!order.payPersonal(team.get(), source.getServer(), player, amount, operation)) {
            line.accept("refused", new Object[0]);
            return 0;
        }
        order.personalStatus(player, line);
        return 1;
    }

    private void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(literal("questweft")
                .then(literal("receipts").requires(source -> source.hasPermission(2))
                        .executes(context -> HandIns.receipts(context, 1))
                        .then(literal("page").then(argument("number", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                                .executes(context -> HandIns.receipts(context, context.getArgument("number", Integer.class)))))
                        .then(argument("operation", UuidArgument.uuid())
                                .then(literal("settled").executes(context -> HandIns.resolve(context, true)))
                                .then(literal("void").executes(context -> HandIns.resolve(context, false)))))
                .then(literal("deliver").then(offer(false)))
                .then(literal("personal").then(argument("task", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .then(offer(true))))
                .then(literal("status").then(argument("task", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(context -> {
                    var source = context.getSource();
                    var team = java.util.Optional.ofNullable(ServerQuestFile.INSTANCE.getOrCreateTeamData(source.getPlayerOrException()));
                    if (team.isEmpty()) return 0;
                    java.util.function.BiConsumer<String, Object[]> line = (key, values) ->
                            source.sendSuccess(() -> Component.translatable("questweft.status." + key, values), false);
                    long id;
                    try { id = Long.parseUnsignedLong(context.getArgument("task", String.class), 16); }
                    catch (NumberFormatException ex) {
                        line.accept("missing", new Object[0]);
                        return 0;
                    }
                    Object task = ServerQuestFile.INSTANCE.getTask(id);
                    if (!(task instanceof ProcessingTask order) || !order.canDescribe(team.get(), source.getPlayerOrException())) {
                        line.accept("missing", new Object[0]);
                        return 0;
                    }
                    if (order.personal()) {
                        order.personalStatus(source.getPlayerOrException(), line);
                        return 1;
                    }
                    order.status(team.get(), source.getServer(), line);
                    return 1;
                })))
                .then(literal("links").executes(context -> links(context.getSource(), ""))
                        .then(argument("search", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                .executes(context -> links(context.getSource(), context.getArgument("search", String.class)))))
                .then(literal("highlight").then(argument("index", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 256))
                        .executes(context -> highlight(context.getSource(), context.getArgument("index", Integer.class)))))
                .then(literal("add").requires(source -> source.hasPermission(2))
                        .then(argument("player", EntityArgument.player()).then(argument("pos", BlockPosArgument.blockPos()).executes(context -> {
                            var source = context.getSource();
                            var entity = source.getLevel().getBlockEntity(BlockPosArgument.getLoadedBlockPos(context, "pos"));
                            var team = java.util.Optional.ofNullable(ServerQuestFile.INSTANCE.getOrCreateTeamData(EntityArgument.getPlayer(context, "player")));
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
                .then(literal("bind").requires(source -> source.hasPermission(2)).then(argument("player", EntityArgument.player())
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
                .then(literal("release").requires(source -> source.hasPermission(2)).then(argument("pos", BlockPosArgument.blockPos()).executes(context -> {
                    var source = context.getSource();
                    var pos = BlockPosArgument.getBlockPos(context, "pos");
                    boolean released = Bindings.of(source.getServer()).release(source.getLevel().dimension(), pos);
                    source.sendSuccess(() -> Component.translatable(released ? "questweft.released" : "questweft.free",
                            pos.toShortString()), true);
                    return released ? 1 : 0;
                })))
                .then(literal("unbind").requires(source -> source.hasPermission(2)).then(argument("player", EntityArgument.player())
                        .executes(context -> bind(context, null)))));
    }

    private static int links(CommandSourceStack source, String search)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var team = ServerQuestFile.INSTANCE.getOrCreateTeamData(source.getPlayerOrException());
        if (team == null || team.isLocked()) return 0;
        source.sendSuccess(() -> Component.translatable("questweft.links"), false);
        Bindings.of(source.getServer()).list(team.getTeamId(), search, (index, text) -> {
            var row = Component.literal(index + ". ");
            if (text == null) row.append(Component.translatable("questweft.highlight.unavailable"));
            else row.append(Component.literal(text).withStyle(style -> style.withUnderlined(true).withClickEvent(
                    new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND,
                            "/questweft highlight " + index))));
            source.sendSuccess(() -> row, false);
        });
        return 1;
    }

    private static int highlight(CommandSourceStack source, int index)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        var team = ServerQuestFile.INSTANCE.getOrCreateTeamData(player);
        if (team == null || team.isLocked()) return 0;
        var target = Bindings.of(player.serverLevel().getServer()).link(team.getTeamId(), index);
        if (target == null || target.getLevel() != player.serverLevel()
                || !target.getBlockPos().closerToCenterThan(player.position(), 96)) {
            source.sendFailure(Component.translatable("questweft.highlight.unavailable"));
            return 0;
        }
        var pos = target.getBlockPos();
        player.serverLevel().sendParticles(player, net.minecraft.core.particles.ParticleTypes.END_ROD, true,
                pos.getX() + .5, pos.getY() + 1.15, pos.getZ() + .5, 24, .3, .2, .3, .01);
        source.sendSuccess(() -> Component.translatable("questweft.highlight", pos.toShortString()), false);
        return 1;
    }

    private int bind(CommandContext<CommandSourceStack> context, BlockEntity target)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = EntityArgument.getPlayer(context, "player");
        var team = java.util.Optional.ofNullable(ServerQuestFile.INSTANCE.getOrCreateTeamData(player));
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
