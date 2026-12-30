package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.XPReward;
import dev.ftb.mods.ftbquests.util.QuestKey;
import dev.ftb.mods.ftbquests.quest.reward.ItemReward;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.util.UUID;

/** Fence retries across separate team and player saves. */
public final class SharedClaims {
    private static final String MARKER = "questweft:last_shared_xp";

    private static final ThreadLocal<Offer> OFFER = new ThreadLocal<>();

    private static final class Offer {
        final Reward reward;
        long units;

        Offer(Reward reward) {
            this.reward = reward;
        }
    }

    public static void offered(ItemReward reward, int count) {
        var current = OFFER.get();
        if (current != null && current.reward == reward) current.units += count;
    }

    static boolean recorded(net.minecraft.server.MinecraftServer server, HandInJournal.Request request) {
        var file = ServerQuestFile.INSTANCE;
        if (file == null) return false;
        var reward = file.getReward(request.task());
        if (reward == null || (request.item().equals("shared_xp") ? reward.getClass() != XPReward.class
                : reward.getClass() != ItemReward.class) || !reward.isTeamReward() || reward.getQuest().id != request.quest()) return false;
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

    private static long count(ServerPlayer player, ItemStack item) {
        var inventory = player.getInventory();
        long total = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (ItemStack.isSameItemSameTags(stack, item)) total += stack.getCount();
        }
        return total;
    }

    private static long count(CompoundTag saved, ItemStack item) {
        long total = 0;
        var stacks = saved.getList("Inventory", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < stacks.size(); i++) {
            var stack = ItemStack.of(stacks.getCompound(i));
            if (ItemStack.isSameItemSameTags(stack, item)) total += stack.getCount();
        }
        return total;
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
            if (conflict == null) conflict = journal.payoutConflict(quest.id, team.getTeamId(), player.getUUID());
            if (conflict != null) {
                HandIns.review(player, conflict);
                return true;
            }
            boolean item = reward.getClass() == ItemReward.class;
            if ((!item && reward.getClass() != XPReward.class) || !reward.isTeamReward()
                    || quest.getTasks().stream().noneMatch(t -> t instanceof ProcessingTask p && p.handIn())) return false;
            if (team.getClaimType(player.getUUID(), reward) != dev.ftb.mods.ftbquests.quest.reward.RewardClaimType.CAN_CLAIM)
                return true;
            var tag = new CompoundTag();
            reward.writeData(tag);
            var stack = item ? ((ItemReward) reward).getItem().copy() : ItemStack.EMPTY;
            int units = item ? ((ItemReward) reward).getCount() : tag.getInt("xp");
            if (units <= 0 || item && stack.isEmpty()) return true;
            boolean alreadyOwned = item && tag.getBoolean("only_one") && player.getInventory().contains(stack);
            int before = team.getCompletionCount(quest);
            long baseline = item ? count(player, stack) : player.totalExperience;
            String marker = item ? "questweft:last_shared_item" : MARKER;
            var request = new HandInJournal.Request(operation, player.getUUID(), team.getTeamId(),
                    quest.id, reward.id, item ? "shared_item" : "shared_xp", units, before);
            if (!journal.begin(request)) return true;
            if (!team.markRewardAsClaimed(player.getUUID(), reward, when)) {
                journal.resolve(operation, true, false);
                return true;
            }
            var offer = new Offer(reward);
            var prior = OFFER.get();
            OFFER.set(offer);
            try {
                reward.claim(player, notify);
            } finally {
                if (prior == null) OFFER.remove();
                else OFFER.set(prior);
            }
            boolean validRoll = !item || (alreadyOwned ? offer.units == 0
                    : offer.units >= units && offer.units <= (long) units + Math.max(0, tag.getInt("random_bonus")));
            long expected = baseline + (item ? offer.units : units);
            boolean reset = quest.canBeRepeated() && team.getCompletionCount(quest) == before + 1;
            if (!reset && !team.isRewardClaimed(player.getUUID(), reward)) {
                HandIns.review(player, operation);
                return true;
            }
            player.getPersistentData().putUUID(marker, operation);
            server.getPlayerList().save(player);
            if (server.isSingleplayerOwner(player.getGameProfile())) server.saveEverything(true, true, true);
            var saved = HandIns.playerSnapshot(server, player);
            var data = saved.getCompound("ForgeData");
            team.saveIfChanged();
            var file = server.getWorldPath(ServerQuestFile.FTBQUESTS_DATA).resolve(team.getTeamId() + ".snbt");
            var snbt = SNBT.read(file);
            // World drops and external destinations cannot be proven by the player's save.
            long actual = item ? count(player, stack) : player.totalExperience;
            long durable = item ? count(saved, stack) : saved.contains("XpTotal") ? saved.getInt("XpTotal") : -1;
            if (validRoll && actual == expected && durable == actual && data.hasUUID(marker)
                    && operation.equals(data.getUUID(marker)) && snbt != null
                    && (reset ? snbt.getCompound("completion_count").getInt(quest.getCodeString()) == before + 1
                    : when > 0 && snbt.getCompound("claimed_rewards").getLong(
                            QuestKey.forReward(player.getUUID(), reward).toString()) == when)) {
                if (journal.resolve(operation, true, true)) HandIns.verifiedReward(team, reward.id);
            } else HandIns.review(player, operation);
        } catch (IOException failure) {
            if (journal.unavailable()) HandIns.paused(player);
            else HandIns.review(player, operation);
            com.mojang.logging.LogUtils.getLogger().error("Could not confirm shared reward claim {}", operation, failure);
        }
        return true;
    }
}
