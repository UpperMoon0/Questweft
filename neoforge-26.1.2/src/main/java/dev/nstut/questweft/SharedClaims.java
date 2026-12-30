package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.json5.Json5Util;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.XPReward;
import dev.nstut.questweft.mixin.PlayerSave;
import de.marhali.json5.Json5Object;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.util.UUID;

/** FTB invokes the reward before recording the team claim. Fence retries across that gap. */
public final class SharedClaims {
    private static final String MARKER = "questweft:last_shared_xp";

    private static int points(net.minecraft.server.MinecraftServer server, Reward reward) {
        var tag = new Json5Object();
        reward.writeData(tag, server.registryAccess());
        return Json5Util.getInt(tag, "xp").orElse(0);
    }

    // A manual claim can reset FTB progress even if the actual XP differed. Check
    // the quest too, since editing away its reward must not lift that fence.
    static boolean canPay(net.minecraft.server.MinecraftServer server, HandInJournal journal, TeamData team,
                          ProcessingTask task, ServerPlayer player) throws IOException {
        var quest = task.getQuest();
        UUID payer = player == null ? null : player.getUUID();
        UUID conflict = journal.conflict(quest.id, team.getTeamId(), payer);
        for (var reward : quest.getRewards()) {
            if (conflict != null) break;
            conflict = journal.conflict(reward.id, team.getTeamId(), payer);
            if (conflict == null && reward.getAutoClaimType() != dev.ftb.mods.ftbquests.quest.reward.RewardAutoClaim.DISABLED
                    && (player == null || reward.getClass() != XPReward.class || !reward.isTeamReward()
                    || points(server, reward) <= 0)) return false;
        }
        if (conflict == null) return true;
        HandIns.review(player, conflict);
        return false;
    }

    static boolean recorded(net.minecraft.server.MinecraftServer server, HandInJournal.Request request) throws IOException {
        var file = ServerQuestFile.getInstance();
        if (file == null || !(file.getReward(request.task()) instanceof XPReward reward)
                || !reward.isTeamReward() || reward.getQuest().id != request.quest()) return false;
        var team = file.getAllTeamData().stream().filter(t -> t.getTeamId().equals(request.team())).findFirst().orElse(null);
        if (team == null) return false;
        team.saveIfChanged();
        var saved = HandIns.savedTeam(server, request.team());
        return team.isRewardClaimed(request.player(), reward) && saved.isRewardClaimed(request.player(), reward)
                || reward.getQuest().canBeRepeated() && team.getCompletionCount(reward.getQuest()) > request.before()
                && saved.getCompletionCount(reward.getQuest()) > request.before();
    }

    private static final ThreadLocal<Attempt> ACTIVE = new ThreadLocal<>();

    private static final class Attempt {
        final Attempt parent = ACTIVE.get();
        final TeamData team;
        final ServerPlayer payer;
        final Reward reward;
        final UUID operation = UUID.randomUUID();
        int before;
        long expected;
        boolean started;
        boolean exact;

        Attempt(TeamData team, ServerPlayer payer, Reward reward) {
            this.team = team;
            this.payer = payer;
            this.reward = reward;
        }
    }

    /** Called only after FTB's pre-claim event allows the native callback. */
    public static boolean grant(Reward reward, ServerPlayer player, java.util.function.BooleanSupplier grant) {
        var attempt = ACTIVE.get();
        if (attempt == null || attempt.reward != reward || attempt.payer != player) return grant.getAsBoolean();
        if (attempt.started || !attempt.team.isRewardReadyToClaim(player.getUUID(), reward)) return false;
        var server = player.level().getServer();
        int xp = points(server, reward);
        if (xp <= 0) return false;
        attempt.before = attempt.team.getCompletionCount(reward.getQuest());
        attempt.expected = (long) player.totalExperience + xp;
        var request = new HandInJournal.Request(attempt.operation, player.getUUID(), attempt.team.getTeamId(),
                reward.getQuest().id, reward.id, "shared_xp", xp, attempt.before);
        try {
            if (!HandIns.journal(server).begin(request)) return false;
        } catch (IOException failure) {
            com.mojang.logging.LogUtils.getLogger().error("Could not record shared XP claim", failure);
            return false;
        }
        attempt.started = true;
        boolean granted = grant.getAsBoolean();
        attempt.exact = granted && player.totalExperience == attempt.expected;
        return granted;
    }

    public static void run(TeamData team, ServerPlayer player, Reward reward, long when, Runnable claim) {
        var server = player.level().getServer();
        var journal = HandIns.journal(server);
        if (!journal.ready()) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("questweft.receipts.unavailable"));
            return;
        }
        var quest = reward.getQuest();
        // An event listener can synchronously try the same claim before the journal begins.
        for (var nested = ACTIVE.get(); nested != null; nested = nested.parent) {
            if (nested.reward.id == reward.id && (nested.team.getTeamId().equals(team.getTeamId())
                    || nested.payer.getUUID().equals(player.getUUID()))) return;
        }
        var attempt = new Attempt(team, player, reward);
        var operation = attempt.operation;
        var outer = ACTIVE.get();
        try {
            UUID conflict = journal.conflict(reward.id, team.getTeamId(), player.getUUID());
            if (conflict != null) {
                HandIns.review(player, conflict);
                return;
            }
            if (reward.getClass() != XPReward.class || !reward.isTeamReward()
                    || quest.getTasks().stream().noneMatch(t -> t instanceof ProcessingTask p && p.handIn())
                    || !team.isRewardReadyToClaim(player.getUUID(), reward)) {
                claim.run();
                return;
            }
            ACTIVE.set(attempt);
            claim.run();
            if (!attempt.started) return;
            int before = attempt.before;
            boolean reset = quest.canBeRepeated() && team.getCompletionCount(quest) == before + 1;
            if (!reset && !team.isRewardClaimed(player.getUUID(), reward)) {
                HandIns.review(player, operation);
                return;
            }
            player.getPersistentData().putString(MARKER, operation.toString());
            ((PlayerSave) server.getPlayerList()).questweft$save(player);
            var saved = HandIns.playerSnapshot(server, player);
            var data = saved.getCompoundOrEmpty("NeoForgeData");
            team.saveIfChanged();
            var disk = HandIns.savedTeam(server, team.getTeamId());
            if (attempt.exact && player.totalExperience == attempt.expected && operation.toString().equals(data.getStringOr(MARKER, ""))
                    && saved.getIntOr("XpTotal", -1) == attempt.expected
                    && (reset ? disk.getCompletionCount(quest) == before + 1
                    : when > 0 && disk.getRewardClaimTime(player.getUUID(), reward).map(java.util.Date::getTime).orElse(0L) == when)) {
                if (journal.resolve(operation, true, true)) HandIns.verifiedReward(team, reward.id, before, reset);
            } else HandIns.review(player, operation);
        } catch (IOException failure) {
            HandIns.review(player, operation);
            com.mojang.logging.LogUtils.getLogger().error("Could not confirm shared XP claim {}", operation, failure);
        } finally {
            if (outer == null) ACTIVE.remove();
            else ACTIVE.set(outer);
        }
    }
}
