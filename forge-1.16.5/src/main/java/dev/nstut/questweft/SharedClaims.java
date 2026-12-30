package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.RewardAutoClaim;
import dev.ftb.mods.ftbquests.quest.reward.XPReward;
import dev.ftb.mods.ftbquests.util.QuestKey;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.server.MinecraftServer;
import org.apache.logging.log4j.LogManager;

import java.io.IOException;
import java.util.UUID;

/** FTB 1605 records the claim before calling Reward.claim. Guard the whole native call. */
public final class SharedClaims {
    private static final String MARKER = "questweft:last_shared_xp";

    private SharedClaims() {}

    // A completion may invoke a native auto-claim immediately. Refuse before
    // reserving the payment if its payout cannot be verified and recovered.
    static boolean canPay(MinecraftServer server, HandInJournal journal, TeamData team,
                          ProcessingTask task, ServerPlayerEntity player) throws IOException {
        UUID payer = player == null ? null : player.getUUID();
        UUID conflict = journal.payoutConflict(task.quest.id, team.uuid, payer);
        for (Reward reward : task.quest.rewards) {
            if (conflict != null) break;
            conflict = journal.conflict(reward.id, team.uuid, payer);
            if (conflict == null && reward.getAutoClaimType() != RewardAutoClaim.DISABLED
                    && (player == null || reward.getClass() != XPReward.class
                    || !reward.isTeamReward() || ((XPReward) reward).xp <= 0)) return false;
        }
        if (conflict == null) return true;
        HandIns.review(player, conflict);
        return false;
    }

    static boolean recorded(MinecraftServer server, HandInJournal.Request request) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        Reward reward = file.getReward(request.task());
        TeamData team = file.getNullableTeamData(request.team());
        if (!(reward instanceof XPReward) || !reward.isTeamReward() || reward.quest.id != request.quest()
                || team == null || !team.isRewardClaimed(request.player(), reward)) return false;
        file.saveNow();
        CompoundNBT saved = SNBT.read(server.getWorldPath(ServerQuestFile.FTBQUESTS_DATA)
                .resolve(request.team() + ".snbt"));
        String key = QuestKey.of(new UUID(0, 0), reward.id).toString();
        return saved != null && saved.getCompound("claimed_rewards").getLong(key)
                == team.getRewardClaimTime(request.player(), reward).getTime();
    }

    public static boolean allowed(TeamData team, ServerPlayerEntity player, Reward reward) {
        try {
            UUID conflict = HandIns.journal(player.getLevel().getServer()).conflict(reward.id, team.uuid, player.getUUID());
            if (conflict == null) return true;
            HandIns.review(player, conflict);
        } catch (IOException failure) {
            // IDs can be reused after editing a quest. Without a trusted guard we cannot
            // distinguish an unrelated native reward from an unsettled former XP claim.
            player.displayClientMessage(new net.minecraft.util.text.StringTextComponent(
                    "Reward claims suspended. Ask an operator to restore Questweft receipts and restart."), false);
        }
        return false;
    }

    // This callback is reached only if FTB accepted a new claim (including its lock and duplicate checks).
    public static void grant(TeamData team, ServerPlayerEntity player, Reward reward, boolean notify) {
        if (reward.getClass() != XPReward.class || !reward.isTeamReward()
                || reward.quest.tasks.stream().noneMatch(t -> t instanceof ProcessingTask && ((ProcessingTask) t).handIn())) {
            reward.claim(player, notify);
            return;
        }
        MinecraftServer server = player.getLevel().getServer();
        HandInJournal journal = HandIns.journal(server);
        UUID operation = UUID.randomUUID();
        int xp = ((XPReward) reward).xp;
        if (xp <= 0) {
            team.resetReward(player.getUUID(), reward);
            return;
        }
        HandInJournal.Request request = new HandInJournal.Request(operation, player.getUUID(), team.uuid,
                reward.quest.id, reward.id, "shared_xp", xp, 0);
        boolean started = false;
        try {
            if (!journal.begin(request)) {
                team.resetReward(player.getUUID(), reward);
                return;
            }
            started = true;
            long expected = (long) player.totalExperience + xp;
            reward.claim(player, notify);
            player.getPersistentData().putUUID(MARKER, operation);
            HandIns.savePlayer(server, player);
            if (server.isSingleplayerOwner(player.getGameProfile())) server.saveAllChunks(true, true, true);
            CompoundNBT saved = HandIns.playerSnapshot(server, player);
            CompoundNBT data = saved.getCompound("ForgeData");
            if (player.totalExperience == expected && data.hasUUID(MARKER) && operation.equals(data.getUUID(MARKER))
                    && saved.contains("XpTotal") && saved.getInt("XpTotal") == expected && recorded(server, request)) {
                if (journal.resolve(operation, true, true)) HandIns.verifiedReward(team, reward);
                else HandIns.review(player, operation);
            } else HandIns.review(player, operation);
        } catch (IOException failure) {
            if (!started) team.resetReward(player.getUUID(), reward);
            else HandIns.review(player, operation);
            LogManager.getLogger().error("Could not confirm shared XP claim {}", operation, failure);
        }
    }
}
