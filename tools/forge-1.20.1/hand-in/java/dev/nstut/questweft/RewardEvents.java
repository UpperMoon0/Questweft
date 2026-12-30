package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.reward.XPReward;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.event.TickEvent.ServerTickEvent;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

/** Disposable fixture for native FTB and Forge reward callbacks. */
@EventBusSubscriber(modid = "questweft")
public final class RewardEvents {
    private static boolean ran;
    private static Runnable nested;
    private static int xpCalls, change = 7;
    private static final long BASE = 0x754000;
    private final MinecraftServer server;
    private final FakePlayer payer, mate;
    private final TeamData team;
    private final Chapter chapter;
    private final HandInJournal journal;
    private int orders;

    private static UUID id(String text) { return UUID.nameUUIDFromBytes(text.getBytes(StandardCharsets.UTF_8)); }
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }

    @SubscribeEvent
    public static void xp(PlayerXpEvent.XpChange event) {
        if (!ran || !(event.getEntity() instanceof FakePlayer)) return;
        check(event.getAmount() == 7, "Wrong XP request");
        xpCalls++;
        if (nested != null) {
            var action = nested;
            nested = null;
            action.run();
        }
        if (change == 0) event.setCanceled(true);
        else if (change != 7) event.setAmount(change);
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        if (ran || !"events".equals(System.getProperty("handIn.step"))
                || !Files.isRegularFile(Path.of("disposable-hand-in-world"))) return;
        ran = true;
        try {
            var test = new RewardEvents(event.getServer());
            test.reentry();
            test.personal(0);
            test.personal(3);
            test.shared(0);
            test.shared(3);
            check(test.journal.open().size() == 4, "Unexpected unresolved operation count");
            check(test.payer.totalExperience == 6 && test.mate.totalExperience == 7
                    && test.payer.getMainHandItem().getCount() == 9, "Final ledger");
            System.out.println("HAND_IN_PASS events live payer=6 teammate=7 bread=9 pending=4");
            event.getServer().halt(false);
        } catch (Throwable e) {
            e.printStackTrace();
            Runtime.getRuntime().halt(72);
        }
    }

    private RewardEvents(MinecraftServer server) throws Exception {
        check(server.isDedicatedServer() && !server.usesAuthentication(), "Dedicated offline worlds only");
        this.server = server;
        var file = ServerQuestFile.INSTANCE;
        journal = HandIns.journal(server);
        var level = server.overworld();
        payer = new FakePlayer(level, new GameProfile(id("OfflinePlayer:WeftA"), "WeftA"));
        mate = new FakePlayer(level, new GameProfile(id("OfflinePlayer:WeftB"), "WeftB"));
        var manager = TeamManagerImpl.INSTANCE;
        manager.playerLoggedIn(null, payer.getUUID(), "WeftA");
        manager.playerLoggedIn(null, mate.getUUID(), "WeftB");
        var party = manager.createParty(mate, "Weft reward party");
        party.join(payer);
        team = file.getOrCreateTeamData(payer);
        check(team.getTeamId().equals(party.getTeamId()) && party.getMembers().size() == 2, "Party creation");
        var pos = new BlockPos(0, 100, 0);
        level.getChunkAt(pos);
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        check(Bindings.of(server).bind(team.getTeamId(), level.getBlockEntity(pos)), "Party binding");
        payer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 24));
        chapter = new Chapter(BASE, file, file.getDefaultChapterGroup());
        chapter.onCreated();
    }

    private ProcessingTask order(boolean personal) {
        long start = BASE + 10L * ++orders;
        var quest = new Quest(start, chapter);
        quest.onCreated();
        var type = ResourceLocation.parse(personal ? "questweft:personal_hand_in" : "questweft:hand_in");
        var task = (ProcessingTask) TaskTypes.TYPES.get(type).createTask(start + 1, quest);
        var config = new CompoundTag();
        config.putLong("count", 3);
        config.putString("output", "minecraft:bread");
        if (personal) config.putInt("personal_xp", 7);
        task.readData(config);
        task.onCreated();
        ServerQuestFile.INSTANCE.refreshIDMap();
        return task;
    }

    private void configure(XPReward reward, boolean shared) {
        var tag = new CompoundTag();
        tag.putBoolean("team_reward", shared);
        tag.putString("auto", "disabled");
        tag.putInt("xp", 7);
        reward.readData(tag);
        check(reward.isTeamReward() == shared, "Reward edit failed");
    }

    private XPReward ready() {
        var task = order(false);
        var quest = task.getQuest();
        var reward = new XPReward(task.id + 1, quest, 7);
        configure(reward, true);
        reward.onCreated();
        ServerQuestFile.INSTANCE.refreshIDMap();
        check(Questweft.deliver(server, payer, team.getTeamId(), 3, id("delivery-" + task.id))
                && team.isCompleted(quest), "Shared hand-in failed");
        return reward;
    }

    private long receipts() throws Exception {
        try (var files = Files.list(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("questweft/hand-ins"))) {
            return files.filter(p -> p.toString().endsWith(".receipt")).count();
        }
    }

    // FTB Quests 2001.4.22 marks a claim before calling XPReward and lacks ClaimRewardEvent.Pre.
    // Deliberately clear its flag inside Forge's XP callback so native eligibility cannot mask a replay.
    private void reentry() throws Exception {
        var reward = ready();
        long before = receipts();
        nested = () -> {
            long claimTime = team.getRewardClaimTime(mate.getUUID(), reward).orElseThrow().getTime();
            check(team.resetReward(mate.getUUID(), reward) && team.getClaimType(payer.getUUID(), reward).canClaim(),
                    "Nested retry not eligible");
            team.claimReward(payer, reward, false);
            check(xpCalls == 1 && !team.isRewardClaimed(payer.getUUID(), reward), "Nested claim entered");
            check(team.markRewardAsClaimed(mate.getUUID(), reward, claimTime), "Restore failed");
        };
        team.claimReward(mate, reward, false);
        team.claimReward(payer, reward, false);
        check(nested == null && xpCalls == 1 && mate.totalExperience == 7 && payer.totalExperience == 0
                && team.isRewardClaimed(payer.getUUID(), reward) && journal.open().isEmpty()
                && receipts() == before + 1, "Nested retry failed");
        System.out.println("HAND_IN_NESTED attempted=1 reentered=0 teammateXP=7 sharedClaims=1");
    }

    private void personal(int amount) throws Exception {
        var task = order(true);
        var operation = id("personal-" + task.id);
        int before = payer.totalExperience, calls = xpCalls, held = payer.getMainHandItem().getCount();
        change = amount;
        check(!task.payPersonal(team, server, payer, 3, operation), "Short payout reported success");
        change = 7;
        var entry = journal.read(operation);
        check(entry.stage() == HandInJournal.Stage.PENDING && entry.request().task() == task.id, "Missing pending debit");
        check(HandIns.resume(server, payer, team, operation) && HandIns.resume(server, payer, team, operation)
                && !task.payPersonal(team, server, payer, 3, id("retry-" + task.id)), "Unexpected fresh payment");
        check(entry.equals(journal.read(operation)) && xpCalls == calls + 1 && payer.totalExperience == before + amount
                && payer.getMainHandItem().getCount() == held - 3 && task.personalProgress(payer) == 3
                && team.getProgress(task) == 0, "Personal shortfall replay");
        System.out.println("HAND_IN_PERSONAL requested=7 actual=" + amount + " personal=3 team=0 stage=PENDING retries=2");
    }

    private void shared(int amount) throws Exception {
        var reward = ready();
        int before = payer.totalExperience, calls = xpCalls;
        change = amount;
        team.claimReward(payer, reward, false);
        change = 7;
        var entry = journal.open().stream().filter(e -> e.request().task() == reward.id).findFirst().orElseThrow();
        check(entry.stage() == HandInJournal.Stage.PENDING && entry.request().item().equals("shared_xp")
                && entry.request().amount() == 7 && entry.request().player().equals(payer.getUUID()), "Wrong pending grant");
        // Restore FTB eligibility to model an interrupted claim save. A native refusal alone cannot prove the guard.
        team.resetReward(payer.getUUID(), reward);
        check(team.getClaimType(payer.getUUID(), reward).canClaim(), "Reward unavailable for replay");
        team.claimReward(payer, reward, false);
        team.claimReward(mate, reward, false);
        if (amount == 0) configure(reward, false);
        else {
            reward.getQuest().getTasks().iterator().next().deleteSelf();
            check(reward.getQuest().getTasks().isEmpty(), "Hand-in removal failed");
        }
        check(team.getClaimType(mate.getUUID(), reward).canClaim(), "Edited reward unavailable");
        team.claimReward(mate, reward, false);
        team.claimReward(payer, reward, false);
        // Also target a different team with the original payer, directly at the native handler.
        var alternate = ServerQuestFile.INSTANCE.getOrCreateTeamData(payer.getUUID());
        check(alternate != team && !alternate.isRewardClaimed(payer.getUUID(), reward), "Missing alternate team");
        alternate.claimReward(payer, reward, false);
        check(xpCalls == calls + 1 && payer.totalExperience == before + amount && mate.totalExperience == 7
                && entry.equals(journal.read(entry.request().operation()))
                && !team.isRewardClaimed(mate.getUUID(), reward) && !alternate.isRewardClaimed(payer.getUUID(), reward),
                "Pending grant bypassed after edit");
        System.out.println("HAND_IN_SHARED requested=7 actual=" + amount + " stage=PENDING retries=5 edit="
                + (amount == 0 ? "individual" : "removed-hand-in"));
    }
}
