package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.reward.XPReward;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.nstut.questweft.api.ResourceEvents;
import net.minecraft.block.Blocks;
import net.minecraft.item.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.server.ServerLifecycleHooks;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = "questweft")
public final class Probe {
    static int tick;
    static boolean warned;
    static void check(boolean value, String error) {
        if (!value) throw new AssertionError(error);
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ++tick != 40) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        check(server.isDedicatedServer() && !server.usesAuthentication(), "dedicated offline only");
        ServerWorld level = server.overworld();
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        boolean damaged = Boolean.getBoolean("damaged");
        UUID id = UUID.nameUUIDFromBytes("OfflinePlayer:WeftA".getBytes(StandardCharsets.UTF_8));
        FakePlayer player = new FakePlayer(level,new GameProfile(id,"WeftA")) {
            @Override public void displayClientMessage(ITextComponent message, boolean overlay) {
                if (message.getString().contains("Reward claims suspended")) warned = true;
            }
        };
        player.setPos(2,90,2);
        TeamData team = file.getData(id);
        dev.ftb.mods.ftbteams.FTBTeamsAPI.getManager().playerLoggedIn(null,id,"WeftA");
        BlockPos pos = new BlockPos(1,90,1);
        level.setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState());
        TileEntity source = level.getBlockEntity(pos);
        check(Bindings.of(server).add(id,source),"link");
        Task fluid = file.getTask(0x72B111);
        Object token = new Object();
        for (String badType : new String[]{null, "BAD:TYPE", "questweft:fluid_production"}) {
            dev.nstut.questweft.api.Processing.record(source,badType,token,null,ItemStack.EMPTY,new ItemStack(Items.BREAD));
            check(team.getProgress(fluid)==0,"recipe event changed fluid quantity");
        }
        for (String bad : new String[]{null,"","water",":water","BAD:ID","minecraft:empty","questweft:missing"}) {
            ResourceEvents.fluidProduced(source,token,null,bad,100);
            check(team.getProgress(fluid)==0,"accepted invalid fluid "+bad);
        }
        ResourceEvents.fluidProduced(source,token,null,"minecraft:water",100);
        ResourceEvents.fluidProduced(source,token,null,"minecraft:water",100);
        check(team.getProgress(fluid)==100,"correction/replay");
        ResourceEvents.fluidProduced(source,new Object(),null,"minecraft:water",100);
        check(team.isCompleted(fluid),"independent operation");
        XPReward reward = (XPReward)file.getReward(0x72B112);
        long start = System.nanoTime();
        team.claimReward(player,reward,false);
        long rewardUs = (System.nanoTime()-start)/1000;
        check(warned==damaged && team.isRewardClaimed(id,reward)!=damaged,"claim flag/warning");
        check(player.totalExperience==(damaged ? 0 : 5),"XP");
        ProcessingTask payment=(ProcessingTask)file.getTask(0x72B104);
        player.setItemInHand(Hand.MAIN_HAND,new ItemStack(Items.BREAD,3));
        UUID operation = UUID.randomUUID();
        start = System.nanoTime();
        boolean paid = payment.payPersonal(team,server,player,1,operation);
        long payUs = (System.nanoTime()-start)/1000;
        check(paid!=damaged && team.getProgress(payment)==(paid ? 1 : 0),"payment");
        check(player.getMainHandItem().getCount()==(paid ? 2 : 3),"debit");
        net.minecraft.command.CommandSource admin = server.createCommandSourceStack();
        String list = "questweft receipts";
        start = System.nanoTime();
        int rows = server.getCommands().performCommand(admin,list);
        long pageUs = (System.nanoTime()-start)/1000;
        check(rows == (damaged ? 0 : 10), "operator listing");
        if (!damaged) {
            String next = list+" after "+new UUID(0,100);
            check(server.getCommands().performCommand(admin,next)==10, "second page");
            check(server.getCommands().performCommand(player.createCommandSourceStack().withPermission(0),next)==0,
                    "unauthorized list");
        }
        System.out.println("RECEIPT_PAGE firstUs="+pageUs+" rows="+rows);
        System.out.println("RECEIPT_PROBE corrected=100 replay=0 next=100 firstRewardUs="+rewardUs+
                " firstHandInUs="+payUs+" xp="+player.totalExperience+" paid="+paid+" warning="+warned);
        server.halt(false);
    }
}
