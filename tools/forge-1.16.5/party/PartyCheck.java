package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbchunks.data.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.data.FTBChunksTeamData;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.ItemReward;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.RewardAutoClaim;
import dev.ftb.mods.ftbquests.quest.reward.XPReward;
import net.minecraft.nbt.CompoundNBT;
import dev.ftb.mods.ftbteams.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.PartyTeam;
import dev.ftb.mods.ftbteams.data.TeamManager;
import dev.ftb.mods.ftbteams.data.TeamRank;
import dev.nstut.questweft.api.StockIdentity;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.BarrelTileEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.server.ServerLifecycleHooks;
import net.minecraftforge.items.IItemHandler;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.UUID;

@Mod.EventBusSubscriber(modid="questweft")
public final class PartyCheck {
    static int tick, reads;
    static final BlockPos BACK = new BlockPos(17,90,2), FACE = new BlockPos(14,90,2);
    static boolean ambiguous;
    static FakePlayer a,b,rival;
    static PartyTeam party;
    static TeamData shared;
    static ProcessingTask pay;
    static MeasurementTask stock;
    static ServerWorld world;
    static TeamManager manager;
    static Bindings links;
    static BarrelTileEntity backing;
    static final class Proxy extends BarrelTileEntity {
        @Override protected IItemHandler createUnSidedHandler() {
            return new IItemHandler() {
                public int getSlots() { reads++; return 1; }
                public ItemStack getStackInSlot(int slot) { reads++; return backing.getItem(slot); }
                public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }
                public ItemStack extractItem(int slot, int n, boolean simulate) { return ItemStack.EMPTY; }
                public int getSlotLimit(int slot) { return 64; }
                public boolean isItemValid(int slot, ItemStack stack) { return false; }
            };
        }
    }

    static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:"+name).getBytes(StandardCharsets.UTF_8));
    }
    static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError(why);
    }
    static FakePlayer player(String name) {
        FakePlayer p = new FakePlayer(world,new GameProfile(id(name),name));
        p.setPos(15,90,2);
        manager.playerLoggedIn(null,p.getUUID(),name);
        p.setItemInHand(Hand.MAIN_HAND,new ItemStack(Items.BREAD,5));
        return p;
    }
    static TeamData data(FakePlayer p) { return ServerQuestFile.INSTANCE.getData(p); }
    static void claim(FakePlayer p, BlockPos pos, boolean acquire) {
        FTBChunksTeamData chunks=FTBChunksAPI.getManager().getData(p);
        ChunkDimPos chunk=new ChunkDimPos(world,pos);
        check((acquire ? chunks.claim(p.createCommandSourceStack(),chunk,false)
                : chunks.unclaim(p.createCommandSourceStack(),chunk,false)).isSuccess(),"claim "+pos+" "+acquire);
        check(acquire ? data(p).uuid.equals(Claims.owner(world.getBlockEntity(pos)))
                : Claims.owner(world.getBlockEntity(pos))==null,"claim attribution");
    }
    // FTB Chunks 1605.3.4-build.220 expects a player object during both
    // ownership transfer and leave. Make that one UUID visible to the native
    // lookup while invoking the synchronous API. Never add a connection.
    interface Action { void run() throws Exception; }
    static void asOnline(FakePlayer player, Action action) throws Exception {
        java.util.Map<UUID, net.minecraft.entity.player.ServerPlayerEntity> online =
                net.minecraftforge.fml.common.ObfuscationReflectionHelper.getPrivateValue(
                        net.minecraft.server.management.PlayerList.class,world.getServer().getPlayerList(),"field_177454_f");
        check(online.putIfAbsent(player.getUUID(),player)==null,"expected offline player");
        try {
            action.run();
        } finally {
            check(online.remove(player.getUUID(),player),"recipient cleanup");
        }
    }
    static void join(FakePlayer owner, FakePlayer member) throws Exception {
        party.invite(owner, Collections.singletonList(member.getGameProfile()));
        party.join(member.createCommandSourceStack());
        check(party.getHighestRank(member.getUUID())==TeamRank.MEMBER && data(member)==data(owner),"member");
    }
    static boolean offer(FakePlayer p,int count,String token) {
        return pay.payPersonal(data(p),world.getServer(),p,count,id(token));
    }
    static void paymentPreflight(MinecraftServer server) throws Exception {
        HandInJournal journal=HandIns.journal(server);
        for(String kind:new String[]{"item","individual","zero","negative","automation"}) {
            Reward reward=kind.equals("item") ? new ItemReward(pay.quest) : new XPReward(pay.quest,7);
            reward.id=0x7BB094;
            CompoundNBT tag=new CompoundNBT();
            tag.putString("auto","no_toast");
            tag.putBoolean("team_reward",!kind.equals("individual"));
            tag.putInt("xp",7);
            reward.readData(tag);
            if(kind.equals("zero")) ((XPReward)reward).xp=0;
            if(kind.equals("negative")) ((XPReward)reward).xp=-1;
            check(reward.getAutoClaimType()!=RewardAutoClaim.DISABLED,"missing auto");
            pay.quest.rewards.add(reward);
            try {
                if(kind.equals("automation")) {
                    check(SharedClaims.canPay(server,journal,shared,pay,a),"positive team XP");
                    check(!HandIns.submit(server,null,shared,pay,id(kind),"minecraft:bread",1,
                            ()->{throw new AssertionError("automation debit");},
                            ()->{throw new AssertionError("automation credit");}),"automation accepted");
                } else {
                    check(!offer(a,1,kind),"unsupported offer "+kind);
                }
                check(journal.read(id(kind))==null && a.getMainHandItem().getCount()==5
                        && pay.personalProgress(a)==0 && shared.getProgress(pay)==0
                        && a.totalExperience==0 && journal.open().isEmpty(),"premature debit "+kind);
            } finally {
                pay.quest.rewards.remove(reward);
            }
        }
        System.out.println("PARTY_CHECK refused auto item, individual XP, zero XP, negative XP and payerless XP before debit");
    }
    static void sample(int expected, boolean allowed) {
        reads=0;
        stock.submitTask(shared,a,ItemStack.EMPTY);
        stock.submitTask(shared,b,ItemStack.EMPTY);
        stock.submitTask(data(rival),rival,ItemStack.EMPTY);
        check(shared.getProgress(stock)==expected,"unexpected stock "+shared.getProgress(stock));
        check((reads>0)==allowed,"unauthorized access "+reads);
        check(data(rival).getProgress(stock)==0,"rival stock");
    }
    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) throws Exception {
        if(!Boolean.getBoolean("partyCheck") || event.phase!=TickEvent.Phase.END || ++tick<40) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        check(server.isDedicatedServer() && !server.usesAuthentication(),"offline only");
        if(tick==40) {
            world=server.overworld();
            manager=FTBTeamsAPI.getManager();
            links=Bindings.of(server);
            a=player("WeftA"); b=player("WeftB"); rival=player("WeftC");
            party=manager.createParty(a,"WorkshopParty").getRight();
            join(a,b);
            shared=data(a);
            check(shared.uuid.equals(party.getId()) && !shared.uuid.equals(data(rival).uuid),"party identity");
            party.promote(a, Collections.singletonList(b.getGameProfile()));
            check(party.getHighestRank(b.getUUID())==TeamRank.OFFICER,"promotion");
            party.demote(a, Collections.singletonList(b.getGameProfile()));
            check(party.getHighestRank(b.getUUID())==TeamRank.MEMBER,"demotion");
            System.out.println("PARTY_CHECK joined promoted demoted with real FTB party");
            stock=(MeasurementTask)ServerQuestFile.INSTANCE.getTask(0x72B211);
            pay=(ProcessingTask)ServerQuestFile.INSTANCE.getTask(0x72B104);
            world.setBlockAndUpdate(BACK,Blocks.BARREL.defaultBlockState());
            backing=(BarrelTileEntity)world.getBlockEntity(BACK);
            backing.setItem(0,new ItemStack(Items.BREAD,32));
            StockIdentity.register(Proxy.class,(proxy,view)->ambiguous ? null : backing);
            world.setBlockAndUpdate(FACE,Blocks.BARREL.defaultBlockState());
            claim(a,FACE,true); claim(a,BACK,true);
            for (BlockPos pos : new BlockPos[]{FACE,FACE.north()}) {
                world.setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState());
                world.removeBlockEntity(pos);
                Proxy proxy=new Proxy();
                world.setBlockEntity(pos,proxy);
                check("questweft.linked".equals(links.toggle(shared.uuid,proxy,a.getUUID())),"link");
                check(!links.add(shared.uuid,proxy) && !links.add(data(rival).uuid,proxy),"duplicate");
            }
            sample(32,true);
            paymentPreflight(server);
            check(offer(a,1,"first") && offer(b,2,"second"),"partial");
            check(!offer(a,1,"first") && !offer(rival,1,"foreign"),"replay or rival");
            check(pay.personalProgress(a)==1 && pay.personalProgress(b)==2 && shared.getProgress(pay)==2,"partial bar");
            System.out.println("PARTY_CHECK opaque aliases stock=32 rival=0 partial=1+2 bar=2");
        } else if(tick==41) {
            claim(a,BACK,false); claim(rival,BACK,true);
            sample(0,false);
            System.out.println("PARTY_CHECK rival backing denied before reading wrapper");
        } else if(tick==42) {
            claim(rival,BACK,false); claim(a,BACK,true);
            ambiguous=true;
            sample(0,false);
            System.out.println("PARTY_CHECK ambiguous backing denied");
        } else if(tick==43) {
            ambiguous=false;
            sample(32,true);
            asOnline(b, () -> party.transferOwnership(a.createCommandSourceStack(), b.getGameProfile()));
            check(party.isOwner(b.getUUID()) && !party.isOwner(a.getUUID()),"ownership");
            asOnline(a, () -> party.leave(a.getUUID()));
            check(data(a)!=shared && data(b)==shared && !offer(a,2,"stale"),"stale team");
            check(offer(b,1,"balance-b") && b.totalExperience==7 && a.totalExperience==0,"offline balance");
            join(b,a);
            check(offer(a,2,"balance-a") && a.totalExperience==7 && b.totalExperience==7,"rejoin balance");
            check(!offer(a,1,"repeat") && !offer(b,1,"repeat-b"),"double payout");
            for (FakePlayer p:new FakePlayer[]{a,b})
                check(p.getMainHandItem().getCount()==2 && pay.personalProgress(p)==3,"receipt balance");
            check(rival.getMainHandItem().getCount()==5 && rival.totalExperience==0,"rival debit");
            System.out.println("PARTY_CHECK restored=32 transfer leave stale-rejected rejoin xp=7/7/0 bread=2/2/5");
            claim(b,FACE,false); claim(b,BACK,false);
            asOnline(a, () -> party.leave(a.getUUID()));
            asOnline(b, () -> party.leave(b.getUUID()));
            check(manager.getTeamByID(shared.uuid)==null && data(a)!=data(b),"disband");
            check(links.terminal(shared.uuid)==null,"deleted party kept terminal");
            party=manager.createParty(b,"SecondWorkshop").getRight();
            join(b,a);
            check(data(a).uuid.equals(party.getId()) && !data(a).uuid.equals(shared.uuid),"new team");
            check(links.terminal(data(a).uuid)==null,"stale terminal");
            claim(b,FACE,true);
            check("questweft.linked".equals(links.toggle(data(a).uuid,world.getBlockEntity(FACE),b.getUUID())),"claim relink");
            check(links.terminal(data(a).uuid)!=null && !offer(a,1,"new-party") && !offer(b,1,"new-party-b"),"new team replay");
            check(a.totalExperience==7 && b.totalExperience==7 && a.getMainHandItem().getCount()==2 && b.getMainHandItem().getCount()==2,"new team balances");
            System.out.println("PARTY_CHECK disband recreated distinct party relinked fresh claim, no repeat payout");
            manager.saveNow();
            ServerQuestFile.INSTANCE.saveNow();
            server.halt(false);
        }
    }
}
