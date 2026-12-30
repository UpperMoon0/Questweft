package dev.nstut.questweft;

import com.feed_the_beast.ftblib.events.team.ForgeTeamDeletedEvent;
import dev.nstut.questweft.api.Metrics;
import com.feed_the_beast.ftbquests.quest.QuestData;
import com.feed_the_beast.ftbquests.quest.ServerQuestFile;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import net.minecraft.command.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;

@Mod(modid = "questweft", name = "Questweft", useMetadata = true, acceptedMinecraftVersions = "[1.12.2]",
        dependencies = "required-after:ftblib@[5.4.7.2,);required-after:ftbquests@[1202.9.0.15,);before:kubejs")
@Mod.EventBusSubscriber(modid = "questweft")
public final class Questweft {
    static boolean deliver(net.minecraft.server.MinecraftServer server, net.minecraft.entity.player.EntityPlayerMP player, short team, int amount, java.util.UUID operation) {
        if (amount < 1 || !player.isEntityAlive() || player.isSpectator() || player.isCreative()) return false;
        net.minecraft.item.ItemStack held = player.getHeldItemMainhand();
        if (held.isEmpty() || held.getCount() < amount) return false;
        net.minecraft.tileentity.TileEntity terminal = Bindings.of(server).terminal(team);
        if (terminal == null) return false;
        net.minecraft.item.ItemStack offer = held.copy();
        offer.setCount(amount);
        return ProcessingTask.surrender(terminal, new net.minecraft.util.ResourceLocation("questweft:hand_in"), operation, offer, () -> {
            if (player.getHeldItemMainhand() != held || held.getCount() < amount) return false;
            held.shrink(amount);
            return true;
        }, player);
    }
    @Mod.EventHandler
    public void optionalBindings(net.minecraftforge.fml.common.event.FMLPreInitializationEvent event) {
        Observation.register();
        if (net.minecraftforge.fml.common.Loader.isModLoaded("kubejs"))
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(KubePlugin.class);
    }

    @SubscribeEvent
    public static void register(RegistryEvent.Register<TaskType> event) {
        CompoundTask.register(event);
        Metrics.register(event, "questweft:furnace_active", "minecraft:blocks/furnace_front_on",
                (tile, filter) -> filter.isEmpty() && tile instanceof net.minecraft.tileentity.TileEntityFurnace
                        ? (((net.minecraft.tileentity.TileEntityFurnace)tile).isBurning() ? 1 : 0) : -1);
        dev.nstut.questweft.api.Processing.register(event, "questweft:chain_production", "minecraft:items/repeater");
        dev.nstut.questweft.api.Processing.register(event, "questweft:item_production", "minecraft:items/iron_ingot");
        dev.nstut.questweft.api.Processing.register(event, "questweft:fluid_production", "minecraft:items/water_bucket");
        dev.nstut.questweft.api.Processing.register(event, "questweft:energy_generation", "minecraft:items/redstone");
        dev.nstut.questweft.api.Processing.register(event, "questweft:energy_consumption", "minecraft:items/coal");
        dev.nstut.questweft.api.Processing.register(event, "questweft:item_throughput", "minecraft:items/hopper");
        dev.nstut.questweft.api.Processing.register(event, "questweft:item_delivery", "minecraft:items/chest");
        dev.nstut.questweft.api.Processing.registerSurrender(event, "questweft:hand_in", "minecraft:items/paper");
        dev.nstut.questweft.api.Processing.registerSurrender(event, "questweft:personal_hand_in", "minecraft:items/paper");
        dev.nstut.questweft.api.Processing.register(event, "questweft:efficiency", "minecraft:items/comparator");
        for (Metric metric : Metric.values()) {
            Metrics.register(event, "questweft:" + metric.key, "minecraft:" + metric.icon, metric::read, metric::identity);
        }
    }

    @SubscribeEvent
    public static void deleted(ForgeTeamDeletedEvent event) {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server != null) Bindings.of(server).unbind(event.getTeam().getUID());
    }

    @SubscribeEvent
    public static void cleanOrders(net.minecraftforge.fml.common.gameevent.TickEvent.ServerTickEvent event) {
        if (event.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server != null && server.getWorld(0) != null) {
            Bindings state = Bindings.of(server);
            state.endTick(server.getTickCounter());
            if (server.getTickCounter() % 20 == 0) state.windows.prune(server.getWorld(0).getTotalWorldTime());
        }
    }

    @SubscribeEvent
    public static void loadReceipts(net.minecraftforge.event.world.WorldEvent.Load event) {
        World world = event.getWorld();
        if (world instanceof net.minecraft.world.WorldServer && world.provider.getDimension() == 0)
            HandIns.load((net.minecraft.world.WorldServer)world);
    }

    @SubscribeEvent
    public static void stopReceipts(net.minecraftforge.event.world.WorldEvent.Unload event) {
        World world = event.getWorld();
        if (world instanceof net.minecraft.world.WorldServer && world.provider.getDimension() == 0)
            HandIns.unload(world.getMinecraftServer());
    }

    @Mod.EventHandler
    public void starting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandBase() {
            @Override public String getName() { return "questweft"; }
            @Override public int getRequiredPermissionLevel() { return 0; }
            // In 1.12.2 even level zero is operator-only for custom commands.
            // execute() still checks level two before any administrative action.
            @Override public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
                return sender instanceof net.minecraft.entity.player.EntityPlayerMP || super.checkPermission(server, sender);
            }
            @Override public String getUsage(ICommandSender sender) {
                return "/questweft personal <task-id> <amount> [uuid] | /questweft deliver <amount> [uuid] | /questweft receipts [<uuid> <settled|void>] | /questweft status <task-id> | /questweft links [page] | /questweft highlight <number> | /questweft release <x> <y> <z> | /questweft <bind|add> <player> <x> <y> <z> | /questweft unbind <player>";
            }

            @Override public void execute(MinecraftServer server, ICommandSender sender, String[] args)
                    throws CommandException {
                if ((args.length == 2 || args.length == 3) && args[0].equals("deliver")) {
                    net.minecraft.entity.player.EntityPlayerMP player = getCommandSenderAsPlayer(sender);
                    QuestData own = ServerQuestFile.INSTANCE.getData(player);
                    int amount = parseInt(args[1], 1);
                    java.util.UUID operation = HandIns.operation(args, 2);
                    if (own != null && HandIns.resume(server, player, own, operation)) return;
                    HandIns.Outcome result = HandIns.command(player.getUniqueID(),
                            () -> own != null && deliver(server, player, own.getTeamUID(), amount, operation));
                    if (result == HandIns.Outcome.REVIEW) return;
                    if (result == HandIns.Outcome.REFUSED)
                        throw new CommandException("questweft.hand_in.refused");
                    sender.sendMessage(new net.minecraft.util.text.TextComponentTranslation("questweft.hand_in.paid", amount));
                    return;
                }
                if ((args.length == 3 || args.length == 4) && args[0].equals("personal")) {
                    net.minecraft.entity.player.EntityPlayerMP player = getCommandSenderAsPlayer(sender);
                    QuestData own = ServerQuestFile.INSTANCE.getData(player);
                    int id;
                    try { id = Integer.parseUnsignedInt(args[1], 16); }
                    catch (NumberFormatException ex) { throw new CommandException("questweft.status.missing"); }
                    Object task = ServerQuestFile.INSTANCE.getTask(id);
                    int amount = parseInt(args[2], 1);
                    java.util.UUID operation = HandIns.operation(args, 3);
                    if (own != null && HandIns.resume(server, player, own, operation)) return;
                    HandIns.Outcome result = HandIns.command(player.getUniqueID(), () -> own != null
                            && task instanceof ProcessingTask && ((ProcessingTask) task).payPersonal(own, server, player, amount, operation));
                    if (result == HandIns.Outcome.REVIEW) return;
                    if (result == HandIns.Outcome.REFUSED)
                        throw new CommandException("questweft.hand_in.refused");
                    ((ProcessingTask) task).personalStatus(player, (key, values) -> sender.sendMessage(
                            new net.minecraft.util.text.TextComponentTranslation("questweft.status." + key, values)));
                    return;
                }
                if (args.length == 2 && args[0].equals("status")) {
                    QuestData own = ServerQuestFile.INSTANCE.getData(getCommandSenderAsPlayer(sender));
                    int id;
                    try { id = Integer.parseUnsignedInt(args[1], 16); }
                    catch (NumberFormatException ex) { throw new CommandException("questweft.status.missing"); }
                    Object task = ServerQuestFile.INSTANCE.getTask(id);
                    if (own == null || !(task instanceof ProcessingTask) || !((ProcessingTask) task).quest.isVisible(own)
                            || getCommandSenderAsPlayer(sender).isSpectator()) throw new CommandException("questweft.status.missing");
                    if (((ProcessingTask) task).personal()) {
                        ((ProcessingTask) task).personalStatus(getCommandSenderAsPlayer(sender), (key, values) -> sender.sendMessage(
                                new net.minecraft.util.text.TextComponentTranslation("questweft.status." + key, values)));
                        return;
                    }
                    ((ProcessingTask) task).status(own, server, (key, values) -> sender.sendMessage(
                            new net.minecraft.util.text.TextComponentTranslation("questweft.status." + key, values)));
                    return;
                }
                if (args.length == 2 && args[0].equals("highlight")) {
                    net.minecraft.entity.player.EntityPlayerMP player = getCommandSenderAsPlayer(sender);
                    QuestData own = ServerQuestFile.INSTANCE.getData(player);
                    if (own == null || player.isSpectator()) throw new CommandException("questweft.highlight.failed");
                    java.util.List<Bindings.Target> targets = Bindings.of(server).all(own.getTeamUID());
                    int index = parseInt(args[1], 1, 256) - 1;
                    if (index >= targets.size()) throw new CommandException("questweft.highlight.failed");
                    Bindings.Target target = targets.get(index);
                    if (target.dimension != player.dimension || player.getDistanceSqToCenter(target.pos) > 1024
                            || !Short.valueOf(own.getTeamUID()).equals(Bindings.validLink(Claims.owner(target),
                                    Bindings.of(server).owner(target))) || target.resolve() == null)
                        throw new CommandException("questweft.highlight.failed");
                    if (!Highlight.show(player, target.pos, server.getTickCounter()))
                        throw new CommandException("questweft.highlight.wait");
                    sender.sendMessage(new net.minecraft.util.text.TextComponentTranslation("questweft.highlight.shown", index+1));
                    return;
                }
                if (args.length >= 1 && args.length <= 2 && args[0].equals("links")) {
                    QuestData own = ServerQuestFile.INSTANCE.getData(getCommandSenderAsPlayer(sender));
                    if (own == null) throw new CommandException("Player has no FTB team");
                    java.util.List<Bindings.Target> links = Bindings.of(server).all(own.getTeamUID());
                    int pages = Math.max(1, (links.size() + 7) / 8);
                    int page = args.length == 2 ? parseInt(args[1], 1, pages) : 1;
                    sender.sendMessage(new net.minecraft.util.text.TextComponentTranslation("questweft.links", links.size(), page, pages));
                    for (int i = (page - 1) * 8; i < Math.min(links.size(), page * 8); i++) {
                        Bindings.Target target = links.get(i);
                        Short owner = Claims.owner(target);
                        String status = owner != null && owner != own.getTeamUID() ? "!" : target.resolve() == null ? "?" : "+";
                        sender.sendMessage(new TextComponentString(status + " " + (i + 1) + ". " + target.block + " ["
                                + target.dimension + "] " + target.pos.getX() + " " + target.pos.getY() + " " + target.pos.getZ()).setStyle(
                                new net.minecraft.util.text.Style().setClickEvent(new net.minecraft.util.text.event.ClickEvent(
                                        net.minecraft.util.text.event.ClickEvent.Action.SUGGEST_COMMAND, "/questweft highlight " + (i + 1)))));
                    }
                    return;
                }
                if (!sender.canUseCommand(2, getName())) throw new CommandException("commands.generic.permission");
                if (args.length >= 1 && args[0].equals("receipts")) {
                    HandIns.receipts(server, sender, args);
                    return;
                }
                if (args.length == 4 && args[0].equals("release")) {
                    BlockPos pos = parseBlockPos(sender, args, 1, false);
                    Bindings.of(server).release(sender.getEntityWorld().provider.getDimension(), pos);
                    sender.sendMessage(new net.minecraft.util.text.TextComponentTranslation("questweft.released"));
                    return;
                }
                boolean bind = args.length == 5 && (args[0].equals("bind") || args[0].equals("add"));
                if (!bind && !(args.length == 2 && args[0].equals("unbind"))) throw new WrongUsageException(getUsage(sender));
                QuestData data = ServerQuestFile.INSTANCE.getData(getPlayer(server, sender, args[1]));
                if (data == null) throw new CommandException("Player has no FTB team");
                Bindings bindings = Bindings.of(server);
                if (bind) {
                    World world = sender.getEntityWorld();
                    BlockPos pos = parseBlockPos(sender, args, 2, false);
                    TileEntity target = world.isBlockLoaded(pos, false) ? world.getTileEntity(pos) : null;
                    if (target == null || target.isInvalid()) throw new CommandException("Choose a loaded block entity");
                    if (!bindings.bind(data.getTeamUID(), target, args[0].equals("bind"))) throw new CommandException("Position already linked or team has 256 targets");
                } else {
                    bindings.unbind(data.getTeamUID());
                }
                sender.sendMessage(new TextComponentString((bind ? "Bound " : "Unbound ") + data.getTeamID()));
            }
        });
    }
}
