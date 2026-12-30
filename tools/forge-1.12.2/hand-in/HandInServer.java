package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.EnumTristate;
import com.feed_the_beast.ftblib.lib.util.NBTUtils;
import com.feed_the_beast.ftbquests.quest.*;
import com.feed_the_beast.ftbquests.quest.reward.*;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import com.feed_the_beast.ftbquests.util.ServerQuestData;
import com.mojang.authlib.GameProfile;
import dev.nstut.questweft.api.Processing;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

@Mod(modid = "qw112test", name = "Questweft recovery fixture", version = "0.0.1", dependencies = "required-after:questweft")
@Mod.EventBusSubscriber(modid = "qw112test")
public final class HandInServer {
    private static final String STEP = System.getProperty("handIn.step", "");
    private static final String PHASE = System.getProperty("handIn.phase", "");
    private static final UUID OP = id("receipt-" + STEP);
    private static final boolean CANCEL = STEP.equals("cancel");
    private static final boolean DAMAGE = STEP.equals("damaged") || STEP.equals("orphan");
    private static final int CONTROL = 0x751005;
    private static final boolean SHARED = CANCEL || STEP.equals("claim") || STEP.equals("split");
    private static final boolean PROVIDER = STEP.equals("provider");
    private static final int TASK = 0x751003, REWARD = 0x751004;
    private static boolean enabled, ran, armed, refused;
    private static File receipt;

    private static UUID id(String key) {
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    @Mod.EventHandler public void prepare(FMLServerAboutToStartEvent event) {
        if (STEP.isEmpty() || !new File("disposable-hand-in-world").isFile()) return;
        MinecraftServer server = event.getServer();
        check(server.isDedicatedServer() && !server.isServerInOnlineMode() && "world".equals(server.getFolderName()),
                "Disposable offline dedicated world only");
        check(STEP.matches("before|removed|credited|claim|split|party|provider|damaged|orphan|cancel") && PHASE.matches("crash|recover|verify"), "Unknown case");
        if (PHASE.equals("crash")) {
            check(!new File("world/level.dat").exists(), "Refusing to replace existing world");
            seed("alpha", 31, "WeftA");
            seed("rival", 32, "WeftB");
        } else if (STEP.equals("party")) {
            File file = new File("world/data/ftb_lib/players/wefta.dat");
            NBTTagCompound player = NBTUtils.readNBT(file);
            player.setString("TeamID", PHASE.equals("recover") ? "rival" : "alpha");
            NBTUtils.writeNBT(file, player);
        }
        enabled = true;
    }

    private static void seed(String team, int number, String name) {
        File root = new File("world/data/ftb_lib");
        new File(root, "teams").mkdirs();
        new File(root, "players").mkdirs();
        NBTTagCompound group = new NBTTagCompound();
        group.setString("ID", team);
        group.setShort("UID", (short) number);
        group.setString("Type", "server");
        NBTUtils.writeNBT(new File(root, "teams/" + team + ".dat"), group);
        NBTTagCompound member = new NBTTagCompound();
        member.setString("Name", name);
        member.setString("UUID", id("OfflinePlayer:" + name).toString());
        member.setString("TeamID", team);
        NBTUtils.writeNBT(new File(root, "players/" + name.toLowerCase(Locale.ROOT) + ".dat"), member);
    }

    private static void interrupt(String step) {
        if (armed && STEP.equals(step)) {
            System.out.println("HAND_IN_HALT " + STEP + " operation=" + OP);
            System.out.flush();
            FMLCommonHandler.instance().exitJava(71, true);
        }
    }

    // FTBLib intentionally excludes FakePlayer from getMembers() during automatic claims.
    private static final class DecliningPayer extends EntityPlayerMP {
        DecliningPayer(WorldServer level) {
            super(level.getMinecraftServer(), level, new GameProfile(id("OfflinePlayer:WeftA"), "WeftA"),
                    new PlayerInteractionManager(level));
        }

        @Override public void sendMessage(net.minecraft.util.text.ITextComponent message) {}

        // Forge 2864 has no veto event for addExperience. Refuse the actual automatic grant.
        @Override public void addExperience(int points) {
            check(armed && points == 7 && !refused, "Unexpected XP request");
            refused = true;
        }
    }

    private static final class Payer extends FakePlayer {
        Payer(WorldServer level, String name) {
            super(level, new GameProfile(id("OfflinePlayer:" + name), name));
        }

        @Override public NBTTagCompound getEntityData() {
            if (armed && receipt.isFile()) interrupt("before");
            return super.getEntityData();
        }

        @Override public void addExperience(int points) {
            super.addExperience(points);
            if (armed && SHARED) {
                check(points == 7 && experienceTotal == 7, "Wrong native payout");
                if (STEP.equals("split")) HandIns.savePlayer(getServer(), this);
                interrupt(STEP);
            }
        }
    }

    @SubscribeEvent public static void saved(PlayerEvent.SaveToFile event) {
        if (event.getEntityPlayer() instanceof Payer) {
            if (DAMAGE) interrupt(STEP);
            interrupt("removed");
            interrupt("party");
        }
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (!enabled || ran || event.phase != TickEvent.Phase.END) return;
        ran = true;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        try {
            run(server);
            System.out.println("HAND_IN_PASS " + STEP + " " + PHASE);
            server.initiateShutdown();
        } catch (Throwable error) {
            error.printStackTrace();
            FMLCommonHandler.instance().exitJava(72, true);
        }
    }

    private static ProcessingTask setup(ServerQuestFile file) {
        Chapter chapter = new Chapter(file);
        chapter.id = 0x751001;
        Quest quest = new Quest(chapter);
        quest.id = 0x751002;
        ProcessingTask order = (ProcessingTask) TaskType.createTask(quest,
                SHARED || PROVIDER ? "questweft:hand_in" : "questweft:personal_hand_in");
        order.id = TASK;
        NBTTagCompound config = new NBTTagCompound();
        config.setString("output", "minecraft:bread");
        config.setLong("count", DAMAGE ? 6 : 3);
        if (!SHARED && !PROVIDER) config.setInteger("personal_xp", 7);
        order.readData(config);
        file.chapters.add(chapter);
        chapter.quests.add(quest);
        quest.tasks.add(order);
        if (DAMAGE) {
            ProcessingTask control = (ProcessingTask) TaskType.createTask(quest, "questweft:personal_hand_in");
            control.id = CONTROL;
            control.readData(config);
            quest.tasks.add(control);
            for (ServerQuestData data : file.getAllData()) data.createTaskData(control);
        }
        if (SHARED) {
            XPReward reward = new XPReward(quest);
            reward.id = REWARD;
            reward.xp = 7;
            reward.team = EnumTristate.TRUE;
            reward.autoclaim = CANCEL ? RewardAutoClaim.NO_TOAST : RewardAutoClaim.DISABLED;
            quest.rewards.add(reward);
        }
        file.refreshIDMap();
        for (ServerQuestData data : file.getAllData()) data.createTaskData(order);
        file.saveNow();
        return order;
    }

    private static void snapshot(EntityPlayerMP payer, ProcessingTask task, ServerQuestData team, int bread, int paid, int progress, int xp) {
        long personal = task.personalProgress(payer);
        long actual = team.getTaskData(task).progress;
        ItemStack held = payer.getHeldItemMainhand();
        System.out.println("HAND_IN_STATE payer=" + payer.getUniqueID() + " team=" + team.getTeamUID()
                + " bread=" + held.getCount() + " personal=" + personal + " progress=" + actual + " xp=" + payer.experienceTotal);
        check(held.getItem() == Items.BREAD && held.getCount() == bread && personal == paid
                && actual == progress && payer.experienceTotal == xp, "Ledger mismatch");
    }

    private static void run(MinecraftServer server) throws Exception {
        boolean crash = PHASE.equals("crash"), recover = PHASE.equals("recover");
        WorldServer level = server.getWorld(0);
        EntityPlayerMP payer = CANCEL ? new DecliningPayer(level) : new Payer(level, "WeftA");
        Payer other = new Payer(level, "WeftB");
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        ServerQuestData team = file.getData("alpha"), rival = file.getData("rival");
        boolean moved = STEP.equals("party") && recover;
        check(team != null && rival != null && team != rival && file.getData(other) == rival
                && file.getData(payer) == (moved ? rival : team), "FTB identities missing");
        ProcessingTask task = crash ? setup(file) : (ProcessingTask) file.getTask(TASK);
        check(task != null && team.taskData.containsKey(TASK), "Missing task");
        BlockPos pos = new BlockPos(0, 100, 0);
        level.getChunk(pos);
        HandInJournal journal = HandIns.journal(server);
        receipt = new File(level.getSaveHandler().getWorldDirectory(), "questweft/hand-ins/" + OP + ".receipt");
        if (crash) {
            level.setBlockState(pos, Blocks.CHEST.getDefaultState());
            check(Bindings.of(server).bind(team.getTeamUID(), level.getTileEntity(pos), true), "Missing terminal");
            payer.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.BREAD, 8));
            HandIns.savePlayer(server, payer);
            server.saveAllWorlds(true);
            level.flush();
            snapshot(payer, task, team, 8, 0, 0, 0);
            if (PROVIDER) {
                UUID declined = id("declined");
                check(!Processing.surrender(level.getTileEntity(pos), "questweft:hand_in", declined,
                        new ItemStack(Items.BREAD, 3), () -> false), "Declined callback accepted");
                check(journal.read(declined).stage() == HandInJournal.Stage.VOID, "Declined debit not void");
                snapshot(payer, task, team, 8, 0, 0, 0);
                System.out.println("HAND_IN_DECLINED operation=" + declined + " stage=VOID");
                armed = true;
                Processing.surrender(level.getTileEntity(pos), "questweft:hand_in", OP, new ItemStack(Items.BREAD, 3), () -> {
                    payer.getHeldItemMainhand().shrink(3);
                    HandIns.savePlayer(server, payer);
                    interrupt("provider");
                    throw new AssertionError("Missed callback interruption");
                });
            } else if (CANCEL) {
                com.feed_the_beast.ftblib.lib.data.Universe.get().getPlayer(payer.getUniqueID()).tempPlayer = payer;
                armed = true;
                check(Questweft.deliver(server, payer, team.getTeamUID(), 3, OP), "Automatic debit refused");
                check(refused, "Missing XP attempt");
                cancelled(server, payer, other, team, task);
                interrupt(STEP);
            } else if (SHARED) {
                check(Questweft.deliver(server, payer, team.getTeamUID(), 3, OP), "Shared debit refused");
                snapshot(payer, task, team, 5, 0, 3, 0);
                armed = true;
                team.claimReward(payer, file.getReward(REWARD), false);
            } else {
                armed = true;
                check(task.payPersonal(team, server, payer, 3, OP), "Personal debit refused");
                interrupt("credited");
            }
            throw new AssertionError("Missed interruption");
        }
        check(level.getSaveHandler().getPlayerNBTManager().readPlayerData(payer) != null, "Player missing");
        check(Bindings.of(server).terminal(team.getTeamUID()) != null, "Binding missing after restart");
        if (DAMAGE || CANCEL) {
            if (DAMAGE) damaged(server, payer, other, team, task, recover);
            else cancelled(server, payer, other, team, task);
            check(rival.getTaskData(task).progress == 0 && other.experienceTotal == 0, "Rival credit");
            return;
        }
        HandInJournal.Entry entry = journal.read(OP);
        check(entry != null && java.util.Objects.equals(entry.request().player(), PROVIDER ? null : payer.getUniqueID())
                && entry.request().team().equals(HandIns.teamId(team)) && entry.request().quest() == task.quest.id
                && entry.request().task() == TASK && entry.request().amount() == 3, "Wrong operation");
        System.out.println("HAND_IN_RECEIPT operation=" + OP + " stage=" + entry.stage() + " quest=" + task.quest.id
                + " task=" + TASK + " amount=3 payerTeam=" + file.getData(payer).getTeamUID());
        try {
            HandIns.receipts(server, other, new String[]{"receipts", OP.toString(), "settled"});
            throw new AssertionError("Rival operator override");
        } catch (net.minecraft.command.CommandException denied) {
            check("commands.generic.permission".equals(denied.getMessage()), "Wrong denial");
        }
        check(!journal.resolve(OP, false, true) && HandIns.resume(server, other, rival, OP), "Rival replay");
        if (PROVIDER) {
            snapshot(payer, task, team, 5, 0, recover ? 0 : 3, 0);
            check(journal.read(id("declined")).stage() == HandInJournal.Stage.VOID, "Declined operation reopened");
            for (UUID token : new UUID[]{OP, id("unsafe-provider-retry"), id("declined")}) {
                check(!Processing.surrender(level.getTileEntity(pos), "questweft:hand_in", token,
                        new ItemStack(Items.BREAD, 3), () -> { throw new AssertionError("Repeated debit"); }),
                        "Unexpected provider credit");
            }
            if (recover) {
                check(journal.read(OP).stage() == HandInJournal.Stage.PENDING, "Provider auto-settlement");
                HandIns.receipts(server, server, new String[]{"receipts"});
                // This provider independently persisted exactly five of the original eight bread.
                team.getTaskData(task).setProgress(3);
                HandIns.saveTeam(team);
                HandIns.receipts(server, server, new String[]{"receipts", OP.toString(), "settled"});
            }
            check(!journal.resolve(OP, true, false), "Provider settlement reversed");
            snapshot(payer, task, team, 5, 0, 3, 0);
        } else if (SHARED) {
            shared(server, payer, other, task, team, recover);
        } else {
            boolean fresh = recover && STEP.equals("before");
            snapshot(payer, task, team, fresh ? 8 : 5, fresh ? 0 : 3, entry.pending() ? 0 : 3, fresh ? 0 : 7);
            check(HandIns.resume(server, payer, file.getData(payer), OP), "Replay refused");
            if (moved) {
                check(journal.read(OP).pending(), "Transferred receipt");
                snapshot(payer, task, team, 5, 3, 0, 7);
            } else {
                if (fresh) {
                    check(!task.payPersonal(team, server, payer, 3, id("retry")), "Uncertain retry accepted");
                    check(journal.resolve(OP, true, false), "Void refused");
                    check(task.payPersonal(team, server, payer, 3, id("fresh")), "New debit refused");
                }
                check(HandIns.resume(server, payer, team, OP) && !journal.resolve(OP, true, false)
                        && !task.payPersonal(team, server, payer, 3, OP), "Second payment");
                snapshot(payer, task, team, 5, 3, 3, 7);
            }
        }
        check(journal.open().size() == (moved ? 1 : 0), "Unexpected unresolved operations");
        check(rival.getTaskData(task).progress == 0 && other.experienceTotal == 0, "Rival credit");
    }

    private static void denied(MinecraftServer server, Payer other, UUID operation) throws Exception {
        for (String[] args : new String[][]{{"receipts"}, {"receipts", operation.toString(), "settled"},
                {"receipts", operation.toString(), "void"}}) {
            try {
                HandIns.receipts(server, other, args);
                throw new AssertionError("Rival could inspect or override receipts");
            } catch (net.minecraft.command.CommandException e) {
                check("commands.generic.permission".equals(e.getMessage()), "Wrong permission failure");
            }
        }
        System.out.println("HAND_IN_PERMISSION " + operation + " rival=list,settled,void denied");
    }

    private static void cancelled(MinecraftServer server, EntityPlayerMP payer, Payer other, ServerQuestData team,
                                  ProcessingTask task) throws Exception {
        HandInJournal journal = HandIns.journal(server);
        Reward reward = ServerQuestFile.INSTANCE.getReward(REWARD);
        check(journal.open().size() == 2 && journal.read(OP).stage() == HandInJournal.Stage.CREDITED,
                "Automatic payment prematurely settled");
        HandInJournal.Entry xp = journal.open().stream().filter(e -> e.request().task() == REWARD).findFirst().get();
        check(xp.stage() == HandInJournal.Stage.PENDING && xp.request().amount() == 7
                && xp.request().player().equals(payer.getUniqueID()), "Cancelled XP missing");
        denied(server, other, xp.request().operation());
        check(team.isRewardClaimed(payer.getUniqueID(), reward), "Expected legacy FTB claim");
        check(HandIns.resume(server, payer, team, OP), "Replay not recognized");
        team.claimReward(payer, reward, false);
        team.claimReward(other, reward, false);
        check(journal.open().size() == 2 && other.experienceTotal == 0, "Reward replay");
        snapshot(payer, task, team, 5, 0, 3, 0);
        System.out.println("HAND_IN_CANCEL payment=CREDITED xp=PENDING operation=" + xp.request().operation());
    }

    private static void damaged(MinecraftServer server, EntityPlayerMP payer, Payer other, ServerQuestData team,
                                ProcessingTask task, boolean recover) throws Exception {
        HandInJournal journal = HandIns.journal(server);
        check(journal.open().size() == 1, "Missing damaged receipt");
        HandInJournal.Entry damaged = journal.open().get(0);
        check(damaged.stage() == HandInJournal.Stage.DAMAGED && damaged.request().operation().equals(OP)
                && damaged.request().player().equals(payer.getUniqueID()) && damaged.request().team().equals(HandIns.teamId(team))
                && damaged.request().quest() == task.quest.id && damaged.request().task() == TASK
                && damaged.request().amount() == 3, "Guard scope mismatch");
        denied(server, other, OP);
        HandIns.receipts(server, server, new String[]{"receipts"});
        for (String action : new String[]{"void", "settled"}) {
            try {
                HandIns.receipts(server, server, new String[]{"receipts", OP.toString(), action});
                throw new AssertionError("Guard allowed settlement");
            } catch (net.minecraft.command.CommandException e) {
                check(e.getMessage().contains("server log"), "Unexpected operator refusal");
            }
        }
        snapshot(payer, task, team, recover ? 5 : 4, 3, 0, 0);
        check(HandIns.resume(server, payer, team, OP), "Damaged operation reopened");
        check(!task.payPersonal(team, server, payer, 3, id("unsafe-retry")), "Damaged debit repeated");
        ProcessingTask control = (ProcessingTask) ServerQuestFile.INSTANCE.getTask(CONTROL);
        if (recover) check(control.payPersonal(team, server, payer, 1, id("control")), "Unrelated payment blocked");
        check(HandIns.resume(server, payer, team, id("control")), "Control replay");
        check(control.personalProgress(payer) == 1 && team.getTaskData(control).progress == 1
                && journal.read(id("control")).stage() == HandInJournal.Stage.SETTLED, "Control payment wrong");
        snapshot(payer, task, team, 4, 3, 0, 0);
        System.out.println("HAND_IN_DAMAGE " + STEP + " original=blocked new=blocked control=SETTLED");
    }

    private static void shared(MinecraftServer server, EntityPlayerMP payer, Payer other, ProcessingTask task,
                               ServerQuestData team, boolean recover) throws Exception {
        Reward reward = ServerQuestFile.INSTANCE.getReward(REWARD);
        boolean split = STEP.equals("split");
        HandInJournal journal = HandIns.journal(server);
        check(journal.read(OP).stage() == HandInJournal.Stage.SETTLED && reward.isTeamReward(), "Payment not settled");
        check(HandIns.resume(server, payer, team, OP) && !Questweft.deliver(server, payer, team.getTeamUID(), 3, OP),
                "Repeated debit");
        snapshot(payer, task, team, 5, 0, 3, recover && !split ? 0 : 7);
        if (recover) {
            check(journal.open().size() == 1, "Missing claim");
            HandInJournal.Request request = journal.open().get(0).request();
            check(request.task() == REWARD && request.amount() == 7 && request.item().equals("shared_xp")
                    && request.player().equals(payer.getUniqueID()), "Wrong claim");
            System.out.println("HAND_IN_REWARD operation=" + request.operation() + " xp=" + request.amount());
            team.claimReward(payer, reward, false);
            team.claimReward(other, reward, false);
            check(!team.isRewardClaimed(payer.getUniqueID(), reward) && !journal.resolve(request.operation(), false, true)
                    && payer.experienceTotal == (split ? 7 : 0) && other.experienceTotal == 0, "Claim replayed");
            if (split) check(team.setRewardClaimed(payer.getUniqueID(), reward), "Claim repair refused");
            HandIns.receipts(server, server, new String[]{"receipts", request.operation().toString(), split ? "settled" : "void"});
            if (!split) team.claimReward(payer, reward, false);
            check(!journal.resolve(request.operation(), true, !split), "Claim settled twice");
        }
        check(team.isRewardClaimed(other.getUniqueID(), reward), "Shared claim missing");
        team.claimReward(payer, reward, false);
        snapshot(payer, task, team, 5, 0, 3, 7);
    }
}
