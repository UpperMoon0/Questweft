package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.XPReward;
import dev.ftb.mods.ftbquests.util.QuestKey;
import dev.nstut.questweft.mixin.PlayerSave;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.util.UUID;

/** FTB invokes the reward before recording the team claim. Fence retries across that gap. */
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

    public static void run(TeamData team, ServerPlayer player, Reward reward, long when, Runnable claim) {
        if (reward.getClass() != XPReward.class || !reward.isTeamReward()
                || reward.getQuest().getTasks().stream().noneMatch(t -> t instanceof ProcessingTask p && p.handIn())
                || !team.isRewardReadyToClaim(player.getUUID(), reward)) {
            claim.run();
            return;
        }
        var server = player.serverLevel().getServer();
        var journal = HandIns.journal(server);
        var quest = reward.getQuest();
        var tag = new CompoundTag();
        reward.writeData(tag, server.registryAccess());
        int xp = tag.getInt("xp");
        if (xp <= 0) {
            claim.run();
            return;
        }
        var operation = UUID.randomUUID();
        int before = team.getCompletionCount(quest);
        var request = new HandInJournal.Request(operation, player.getUUID(), team.getTeamId(), quest.id,
                reward.id, "shared_xp", xp, before);
        try {
            UUID conflict = journal.conflict(request);
            if (conflict != null || !journal.begin(request)) {
                HandIns.review(player, conflict == null ? operation : conflict);
                return;
            }
            claim.run();
            boolean reset = quest.canBeRepeated() && team.getCompletionCount(quest) == before + 1;
            if (!reset && !team.isRewardClaimed(player.getUUID(), reward)) {
                HandIns.review(player, operation);
                return;
            }
            player.getPersistentData().putUUID(MARKER, operation);
            ((PlayerSave) server.getPlayerList()).questweft$save(player);
            if (server.isSingleplayerOwner(player.getGameProfile())) server.saveEverything(true, true, true);
            var saved = HandIns.playerSnapshot(server, player);
            var data = saved.getCompound("NeoForgeData");
            team.saveIfChanged();
            var file = server.getWorldPath(ServerQuestFile.FTBQUESTS_DATA).resolve(team.getTeamId() + ".snbt");
            var snbt = SNBT.read(file);
            if (data.hasUUID(MARKER) && operation.equals(data.getUUID(MARKER))
                    && saved.getInt("XpTotal") == player.totalExperience && snbt != null
                    && (reset ? snbt.getCompound("completion_count").getInt(quest.getCodeString()) == before + 1
                    : when > 0 && snbt.getCompound("claimed_rewards").getLong(
                            QuestKey.forReward(player.getUUID(), reward).toString()) == when)) {
                journal.resolve(operation, true, true);
            } else HandIns.review(player, operation);
        } catch (IOException failure) {
            HandIns.review(player, operation);
            com.mojang.logging.LogUtils.getLogger().error("Could not confirm shared XP claim {}", operation, failure);
        }
    }
}
