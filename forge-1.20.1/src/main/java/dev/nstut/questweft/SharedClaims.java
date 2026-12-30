package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.XPReward;
import dev.ftb.mods.ftbquests.util.QuestKey;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.util.UUID;

/** Fence retries across separate team and player saves. */
public final class SharedClaims {
    private static final String MARKER = "questweft:last_shared_xp";

    static boolean recorded(net.minecraft.server.MinecraftServer server, HandInJournal.Request request) {
        var file = ServerQuestFile.INSTANCE;
        if (file == null || !(file.getReward(request.task()) instanceof XPReward reward)
                || !reward.isTeamReward() || reward.getQuest().id != request.quest()) return false;
        var team = file.getAllTeamData().stream().filter(t -> t.getTeamId().equals(request.team())).findFirst().orElse(null);
        if (team == null) return false;
        team.saveIfChanged();
        var saved = SNBT.read(server.getWorldPath(ServerQuestFile.FTBQUESTS_DATA).resolve(request.team() + ".snbt"));
        if (saved == null) return false;
        return team.isRewardClaimed(request.player(), reward)
                && saved.getCompound("claimed_rewards").contains(QuestKey.forReward(request.player(), reward).toString())
                || reward.getQuest().canBeRepeated() && team.getCompletionCount(reward.getQuest()) > request.before()
                && saved.getCompound("completion_count").getInt(reward.getQuest().getCodeString()) > request.before();
    }

    /** Forge FTB 2001 marks the claim before calling Reward.claim. Fence both steps. */
    public static boolean intercept(TeamData team, ServerPlayer player, Reward reward, boolean notify, long when) {
        var server = player.serverLevel().getServer();
        var journal = HandIns.journal(server);
        if (journal.unavailable()) { HandIns.paused(player); return true; }
        var quest = reward.getQuest();
        var operation = UUID.randomUUID();
        try {
            UUID conflict = journal.conflict(reward.id, team.getTeamId(), player.getUUID());
            if (conflict != null) {
                HandIns.review(player, conflict);
                return true;
            }
            if (reward.getClass() != XPReward.class || !reward.isTeamReward()
                    || quest.getTasks().stream().noneMatch(t -> t instanceof ProcessingTask p && p.handIn())) return false;
            if (team.getClaimType(player.getUUID(), reward) != dev.ftb.mods.ftbquests.quest.reward.RewardClaimType.CAN_CLAIM)
                return true;
            var tag = new CompoundTag();
            reward.writeData(tag);
            int xp = tag.getInt("xp");
            if (xp <= 0) return true;
            int before = team.getCompletionCount(quest);
            long expected = (long) player.totalExperience + xp;
            var request = new HandInJournal.Request(operation, player.getUUID(), team.getTeamId(),
                    quest.id, reward.id, "shared_xp", xp, before);
            if (!journal.begin(request)) return true;
            if (!team.markRewardAsClaimed(player.getUUID(), reward, when)) {
                journal.resolve(operation, true, false);
                return true;
            }
            reward.claim(player, notify);
            boolean reset = quest.canBeRepeated() && team.getCompletionCount(quest) == before + 1;
            if (!reset && !team.isRewardClaimed(player.getUUID(), reward)) {
                HandIns.review(player, operation);
                return true;
            }
            player.getPersistentData().putUUID(MARKER, operation);
            server.getPlayerList().save(player);
            if (server.isSingleplayerOwner(player.getGameProfile())) server.saveEverything(true, true, true);
            var saved = HandIns.playerSnapshot(server, player);
            var data = saved.getCompound("ForgeData");
            team.saveIfChanged();
            var file = server.getWorldPath(ServerQuestFile.FTBQUESTS_DATA).resolve(team.getTeamId() + ".snbt");
            var snbt = SNBT.read(file);
            if (player.totalExperience == expected && data.hasUUID(MARKER) && operation.equals(data.getUUID(MARKER))
                    && saved.contains("XpTotal") && saved.getInt("XpTotal") == expected && snbt != null
                    && (reset ? snbt.getCompound("completion_count").getInt(quest.getCodeString()) == before + 1
                    : when > 0 && snbt.getCompound("claimed_rewards").getLong(
                            QuestKey.forReward(player.getUUID(), reward).toString()) == when)) {
                if (journal.resolve(operation, true, true)) HandIns.verifiedReward(team, reward.id);
            } else HandIns.review(player, operation);
        } catch (IOException failure) {
            if (journal.unavailable()) HandIns.paused(player);
            else HandIns.review(player, operation);
            com.mojang.logging.LogUtils.getLogger().error("Could not confirm shared XP claim {}", operation, failure);
        }
        return true;
    }
}
