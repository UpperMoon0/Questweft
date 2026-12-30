package dev.nstut.questweft;

import com.feed_the_beast.ftbquests.quest.ServerQuestFile;
import com.feed_the_beast.ftbquests.quest.reward.Reward;
import com.feed_the_beast.ftbquests.quest.reward.XPReward;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.util.ServerQuestData;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.util.UUID;

/** Legacy FTB marks the claim (or resets the quest) before it invokes the XP reward. */
public final class SharedClaims {
    private static final String MARKER = "questweft:last_shared_xp";

    public interface Original {
        void questweft$claim(EntityPlayerMP player, Reward reward, boolean notify);
    }

    private SharedClaims() {}

    // FTB may attempt every automatic reward in a single login callback.
    private static final java.util.Map<EntityPlayerMP, Long> notices = new java.util.WeakHashMap<>();
    private static boolean notifyOnce(EntityPlayerMP player) {
        long now = System.nanoTime();
        Long last = notices.get(player);
        if (last != null && now - last < 5_000_000_000L) return false;
        notices.put(player, now);
        return true;
    }

    // The claim hook below can attest only exact, positive team XP.
    private static boolean teamXp(Reward reward) {
        return reward.getClass() == XPReward.class && reward.isTeamReward();
    }

    static String payoutProblem(com.feed_the_beast.ftbquests.quest.Quest quest) {
        for (Reward reward : quest.rewards) {
            if (reward.getAutoClaimType() == com.feed_the_beast.ftbquests.quest.reward.RewardAutoClaim.DISABLED)
                continue;
            if (!teamXp(reward) || ((XPReward) reward).xp <= 0)
                return "Use manual claims or positive team XP for automatic hand-in rewards";
        }
        return "";
    }

    private static boolean handIn(Reward reward) {
        for (Task task : reward.quest.tasks)
            if (task instanceof ProcessingTask && ((ProcessingTask) task).handIn()) return true;
        return false;
    }

    static boolean recorded(HandInJournal.Request request) throws IOException {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        Reward reward = file.getReward((int) request.task());
        if (reward == null || !teamXp(reward)
                || reward.quest.id != request.quest() || ((XPReward) reward).xp != request.amount()) return false;
        ServerQuestData team = file.getData((short) request.team().getLeastSignificantBits());
        if (team == null) return false;
        NBTTagCompound saved = HandIns.saveTeam(team);
        boolean claimed = team.isRewardClaimed(request.player(), reward);
        for (int id : saved.getIntArray("ClaimedTeamRewards")) if (id == reward.id) return claimed;
        // Legacy FTB clears all progress and claims on the final repeatable reward.
        // There is no persistent completion counter on this port.
        if (claimed || !reward.quest.canRepeat || !handIn(reward) || !saved.hasKey("Tasks")) return false;
        for (Task task : reward.quest.tasks) {
            if (team.getTaskData(task).progress != 0 || saved.getCompoundTag("Tasks").hasKey(task.getCodeString()))
                return false;
        }
        return true;
    }

    public static void run(ServerQuestData team, EntityPlayerMP player, Reward reward, boolean notify) {
        MinecraftServer server = player.getServer();
        if (server == null || !server.isCallingFromMinecraftThread()) return;
        HandInJournal journal = HandIns.journal(server);
        UUID operation = null;
        UUID payer = player.getUniqueID();
        try {
            // Check prior receipts before checking edited reward types, scopes or tasks.
            UUID conflict = journal.conflict(reward.id, HandIns.teamId(team), payer);
            if (conflict != null) {
                HandIns.review(player, conflict);
                return;
            }
            if (!teamXp(reward) || !handIn(reward)) {
                ((Original) team).questweft$claim(player, reward, notify);
                return;
            }
            if (ServerQuestFile.INSTANCE.getData(player) != team) return;
            if (team.isRewardClaimed(payer, reward) || !reward.quest.isComplete(team)) return;
            int amount = ((XPReward) reward).xp;
            if (amount <= 0) return;
            long expected = (long) player.experienceTotal + amount;
            operation = UUID.randomUUID();
            HandInJournal.Request request = new HandInJournal.Request(operation, payer, HandIns.teamId(team),
                    reward.quest.id, reward.id, "shared_xp", amount, player.experienceTotal);
            if (!journal.begin(request)) return;
            ((Original) team).questweft$claim(player, reward, notify);
            boolean exact = player.experienceTotal == expected;
            player.getEntityData().setString(MARKER, operation.toString());
            HandIns.savePlayer(server, player);
            NBTTagCompound saved = HandIns.playerSnapshot(server, player);
            if (exact && player.experienceTotal == expected && saved.hasKey("XpTotal")
                    && saved.getInteger("XpTotal") == expected
                    && operation.toString().equals(saved.getCompoundTag("ForgeData").getString(MARKER))
                    && recorded(request)) {
                if (journal.resolve(operation, true, true)) HandIns.verifiedReward(team, reward.id);
            } else HandIns.review(player, operation);
        } catch (HandInJournal.Preparing loading) {
            if (notifyOnce(player)) player.sendMessage(new net.minecraft.util.text.TextComponentString(
                    loading.getMessage() + " Rejoin for automatic rewards."));
        } catch (IOException failure) {
            if (operation == null && !notifyOnce(player)) return;
            UUID affected = journal.failureOperation();
            if (affected != null) player.sendMessage(new net.minecraft.util.text.TextComponentString(
                    "Reward claim blocked. Ask an operator to check receipt " + affected));
            else if (operation != null) HandIns.review(player, operation);
            else player.sendMessage(new net.minecraft.util.text.TextComponentString(
                    "Reward claim blocked. Ask an operator to check the receipt index and server log."));
            HandIns.LOG.error("Could not verify reward claim {}", reward.id, failure);
        }
    }
}
