"""Generate disposable two-player instrumentation against the pinned combined fixture."""
from pathlib import Path
import sys
out = Path(sys.argv[1])
s = Path('packbench/PackBench.java').read_text().replace("serverSideOnly = true", 'serverSideOnly = true, acceptableRemoteVersions = "*"')
s = s.replace('import net.minecraftforge.common.util.FakePlayer;', '''import net.minecraft.entity.player.EntityPlayerMP;
import java.io.File;
import com.feed_the_beast.ftblib.lib.util.NBTUtils;
import net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent;''')
a=s.index('        for (int team = 0; team < 2; team++) {')
s=s[:a]+s[s.index('        Quest quest =',a):]
s=s.replace('FakePlayer','EntityPlayerMP').replace('SAMPLES = 200','SAMPLES = Integer.getInteger("samples", 7200)')
s=s.replace('tag.setInteger("duration", 1000)', 'tag.setInteger("duration", 32000)')
s=s.replace('private static int ticks;', '''private static int ticks;
    private static int count, excess;
    private static boolean playing;
    private static java.lang.ref.WeakReference<TileEntity> retired;
    @Mod.EventHandler public void prepare(FMLServerAboutToStartEvent event) {
        File players = new File("world/data/ftb_lib/players");
        players.mkdirs();
        for (int i=0; i<2; i++) {
            String name = "Weft" + (char)('A'+i);
            NBTTagCompound player = new NBTTagCompound();
            player.setString("Name", name);
            player.setString("UUID", UUID.nameUUIDFromBytes(("OfflinePlayer:"+name).getBytes(StandardCharsets.UTF_8)).toString());
            player.setString("TeamID", "storage"+(51+i));
            NBTUtils.writeNBT(new File(players, name.toLowerCase(java.util.Locale.ROOT)+".dat"), player);
        }
    }''')
s=s.replace('|| second == null', '|| !playing || second == null')
s=s.replace('        loadTick(server, world);','''        if (ticks == 1 && !playing) {
            if (server.getPlayerList().getPlayers().size() < 2) return;
            for (int i=0; i<2; i++) {
                String name = "Weft" + (char)('A'+i);
                observers[i] = server.getPlayerList().getPlayerByUsername(name);
                if (observers[i] == null || observers[i].ticksExisted < 40) return;
                check(ServerQuestFile.INSTANCE.getData(observers[i]).getTeamUID() == 51+i, "wrong team "+name);
                System.out.println("SOAK "+name+" "+observers[i].getUniqueID()+" team="+(51+i));
            }
            playing = true;
        }
        if (playing && ticks <= WARM + SAMPLES) check(server.getPlayerList().getPlayers().size()==2, "disconnect");
        loadTick(server, world);''')
s=s.replace('if (ticks == 150)', '''if (ticks % 100 == 0) {
                for (TileEntity tile : new TileEntity[]{machine, second}) {
                    IInventory f = (IInventory) tile;
                    for (int i=5; i<8; i++) {
                        ItemStack output = f.getStackInSlot(i+3);
                        if (!output.isEmpty()) {
                            check(output.getItem()==Items.IRON_INGOT, "unexpected output");
                            count += output.getCount();
                            f.setInventorySlotContents(i+3, ItemStack.EMPTY);
                        }
                        if (f.getStackInSlot(i).isEmpty()) f.setInventorySlotContents(i,new ItemStack(Blocks.IRON_ORE,2));
                    }
                }
                if (mill.getStackInSlot(0).isEmpty()) {
                    excess += mill.getStackInSlot(1).getCount();
                    for (int i=1; i<mill.getSizeInventory(); i++) mill.setInventorySlotContents(i, ItemStack.EMPTY);
                    mill.setInventorySlotContents(0,new ItemStack(Blocks.WOOL,2));
                }
            }
            if (ticks % 600 == 0) {
                System.out.println("SOAK tick="+ticks+" heap="+heap()+" subs="+state.subscriptions.size()+" ingots="+count+" string="+excess+" team="+progress(TEAM)+" rival="+progress(RIVAL)+" hold="+active[0][0].progress+" packets="+encoded);
                if (ticks%2400==0) save(server, world);
            }
            if (ticks == 150)''')
a=s.index('            check(polls ==')
b=s.index('            ledger();',a)
s=s[:a]+'''            check(polls == TEAMS * 8 * (ticks-1), "Wrong poll count " + polls);
            check(state.subscriptions.size() == 16, "Missing subscriptions");
            for (TaskData[] group : active) for (TaskData metric : group)
                check(metric.progress >= SAMPLES-40, "hold="+metric.progress);
            for (TileEntity tile : new TileEntity[]{machine,second})
                for (int j=8;j<11;j++) count+=((IInventory)tile).getStackInSlot(j).getCount();
            check(progress(TEAM)==progress(RIVAL) && progress(TEAM)*2==count && count>0,"ingots="+count+" team="+progress(TEAM)+" rival="+progress(RIVAL));
            System.out.println("SOAK total="+count+" team="+progress(TEAM)+" rival="+progress(RIVAL)+" primary="+(excess+mill.getStackInSlot(1).getCount()));
''' + s[b:]
s=s.replace('ingots=6 team=', 'team=').replace('TEAMS * 8 * (WARM + SAMPLES)', 'TEAMS * 8 * (WARM + SAMPLES - 1)')
a=s.index('        check(mill.getStackInSlot(0)')
b=s.index('        ServerQuestFile file',a)
s=s[:a]+s[b:]
s=s.replace('id == TASK - 1 ? 2 : 1','id == TASK - 1 ? (excess+mill.getStackInSlot(1).getCount())/2 : 1')
s=s.replace('check(encoded == updates && packets == updates && payloadBytes >= encoded','check(encoded >= updates && updates>0 && payloadBytes >= encoded')
s=s.replace('            state.unbind(TEAM);','''            retired = new java.lang.ref.WeakReference<>(machine);
            machine = second = null;
            rs=null; chest=null; cpu=null; mill=null; plan=null;
            Arrays.fill(observers,null);
            state.unbind(TEAM);''')
s=s.replace('            finished = true;','''            System.out.println("SOAK weakCleared="+(retired.get()==null));
            new File("complete").createNewFile();
            finished = true;''')
s = s.replace('    private static int count, excess;', '''    private static int count, excess, transported;
    private static final BlockPos SOURCE = POS.south(10).east(6);
    private static void logistics(WorldServer world) {
        if (ticks == 10) {
            world.setBlockState(SOURCE, Blocks.CHEST.getDefaultState());
            world.setBlockState(SOURCE.east(4), Blocks.CHEST.getDefaultState());
            for (int i=1;i<=3;i++) world.setBlockState(SOURCE.east(i), MekanismBlocks.Transmitter.getStateFromMeta(3));
        }
        if (ticks == 30) {
            mekanism.common.tile.transmitter.TileEntitySidedPipe pull = (mekanism.common.tile.transmitter.TileEntitySidedPipe)world.getTileEntity(SOURCE.east());
            pull.connectionTypes[EnumFacing.WEST.ordinal()] = mekanism.common.tile.transmitter.TileEntitySidedPipe.ConnectionType.PULL;
            pull.refreshConnections();
        }
        if (ticks >= 50 && ticks % 200 == 50) {
            IInventory src = (IInventory)world.getTileEntity(SOURCE);
            IInventory dst = (IInventory)world.getTileEntity(SOURCE.east(4));
            ItemStack items = dst.getStackInSlot(0);
            if (ticks > 50) {
                check(items.getItem()==Items.DIAMOND && items.getCount()==4 && src.getStackInSlot(0).isEmpty(),"transport tick="+ticks+" items="+items);
                transported+=4;
                dst.setInventorySlotContents(0, ItemStack.EMPTY);
            }
            if (ticks < WARM+SAMPLES) src.setInventorySlotContents(0,new ItemStack(Items.DIAMOND,4));
        }
    }''')
s = s.replace('        loadTick(server, world);','        logistics(world);\n        loadTick(server, world);')
s=s.replace('"SOAK total="+count','"SOAK transported="+transported+" total="+count')
# Install tasks before login, but only load the remote machine chunk when both players are present.
a = s.index('        world.setBlockState(POS,')
b = s.index('        Quest quest = file.getTask(RS)',a)
machines = s[a:b]
s = s[:a]+s[b:]
s = s.replace('''            check(!world.isBlockLoaded(POS, false), "Chunk already loaded");
            world.getChunk(POS);''','')
s = s.replace('            playing = true;', '''            Bindings state = Bindings.of(server);
            check(!world.isBlockLoaded(POS, false), "premature load");
            world.getChunk(POS);
''' + machines + '''            playing = true;''')
s=s.replace('check(node != null && node.isActive() && cpu.getCluster() != null && rs.canRun(), "Storage offline");','''check(node != null && node.isActive() && cpu.getCluster() != null && rs.canRun(), "Storage offline tick="+ticks+" node="+node+" cluster="+cpu.getCluster()+" rs="+rs.canRun());''')
s=s.replace('            System.out.println("SOAK "+name','            if (i==1 || server.getPlayerList().getPlayerByUsername("WeftB").ticksExisted>=40) System.out.println("SOAK "+name')
s=s.replace('            retired = new', '''            new File("disconnect").createNewFile();
            for (EntityPlayerMP observer : observers) observer.connection.disconnect(new net.minecraft.util.text.TextComponentString("Trial finished"));
            world.setBlockToAir(SOURCE.east(4));
            retired = new''')
s=s.replace('            loadStart(server, world);', '            loadStart(server, world);\n            if (!playing) { ticks++; return; }')
s=s.replace('if (ticks == 0) {\n\n        }','')
s=s.replace('            playing = true;', '''            // Real players keep the line in view. Do not install a Forge chunk ticket.
            for (int i=0;i<2;i++) {
                BlockPos platform = POS.add(8+i,6,8);
                world.setBlockState(platform, Blocks.STONE.getDefaultState());
                observers[i].connection.setPlayerLocation(platform.getX()+0.5,platform.getY()+1,
                        platform.getZ()+0.5,90,45);
            }
            playing = true;''')
s=s.replace('            if (ticks > 50) {','''            if (ticks > 50) {
                System.out.println("SOAK transfer tick="+ticks+" received="+items.getCount()+" source="+src.getStackInSlot(0).getCount());''')
(out/'PackBench.java').write_text(s)
