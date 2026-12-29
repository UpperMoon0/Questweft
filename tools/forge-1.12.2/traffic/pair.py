"""Derive the simultaneous two-client trial from the tested repair fixtures in a disposable copy."""
from pathlib import Path
import sys

work = Path(sys.argv[1])
client = work / 'WeftA/forge-1.12.2/src/editorTest/java/dev/nstut/questweft/DiagnosticClient.java'
s = client.read_text().replace('ticks > 1300', 'ticks > 3600').replace('++stable < 15', '++stable < 85')
s = s.replace('boolean repairs = new File(root, "repairs").isFile();', '''
        boolean rival = mc.player.getName().equals("WeftB");
        boolean repairs = !rival;
        if (rival) {
            if (new File(root, "paid").isFile() && deliveries == 0) deliver(mc);
            if (new File(root, "complete").isFile()) {
                if (duplicates != 1 || mc.player.experienceTotal != 0 || mc.player.getHeldItemMainhand().getCount() != 8)
                    throw new AssertionError("Rival inventory");
                System.out.println("PAIR_RIVAL_OK bread=8 xp=0");
                root = null;
                mc.shutdown();
                return;
            }
            task = file.getTask(task.id + ((ticks / 80) % 7));
        }''')
s = s.replace('        boolean rival = mc.player.getName().equals("WeftB");\n        boolean reconnect', '        boolean reconnect')
s = s.replace('if (!text.contains(expected))', '''if (rival) {
                if (file.self.getTaskData(task).progress != 0) throw new AssertionError("Rival progress " + text);
                if (text.contains("Use your linker") && ticks % 10 == 0)
                    System.out.println("PAIR_RIVAL_UI " + task.id + " " + text);
                return;
            }
            if (!text.contains(expected))''')
s = s.replace('if (stage == 6 &&', '''if (stage == 0 && !new File(root, "both").isFile()) return;
            if (stage == 6 &&''')
start = s.index('                    stage = 15;')
end = s.index('                }', start)
s = s[:start] + '''                    System.out.println("PAIR_OWNER_OK");
                    root = null;
                    mc.shutdown();
''' + s[end:]
client.write_text(s)
server = Path('repairs/RepairServer.java').read_text()
server = server.replace('static int deliveries, offline;', '''static int deliveries, offline, pairTicks, rivalOffers;
    static boolean equipped;
    static long[] times = new long[4000];
    static final UUID RIVAL = UUID.nameUUIDFromBytes("OfflinePlayer:WeftB".getBytes(java.nio.charset.StandardCharsets.UTF_8));''')
server = server.replace('check(sender.getUniqueID().equals(OWNER)', '''if (sender.getUniqueID().equals(RIVAL)) {
            check(deliveries == 2 && ++rivalOffers == 1);
            System.out.println("PAIR_RIVAL_COMMAND " + RIVAL);
            return;
        }
        check(sender.getUniqueID().equals(OWNER)''')
server = server.replace('        for (EntityPlayerMP player : server.getPlayerList()', '''        if (server.getPlayerList().getPlayers().size() == 2) {
            if (pairTicks == 0) new File("both").createNewFile();
            times[pairTicks++] = server.tickTimeArray[server.getTickCounter() % 100];
            if (pairTicks % 100 == 0) System.out.println("PAIR_TICKS " + pairTicks + " subscriptions=" + state.subscriptions.size());
        }
        for (EntityPlayerMP player : server.getPlayerList()''')
server = server.replace('            if (player.ticksExisted < 10 ||', '''            if (player.getUniqueID().equals(RIVAL)) {
                if (player.ticksExisted < 10) continue;
                QuestData rival = file.getData(player);
                check(rival.getTeamUID() == 32 && !player.canUseCommand(2, "questweft"));
                if (!equipped) {
                    player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.BREAD, 8));
                    equipped = true;
                }
                check(player.experienceTotal == 0 && player.getHeldItemMainhand().getCount() == 8);
                for (int i=0; i<=8; i++) if (i != 7) check(rival.getTaskData(file.getTask(ID+i)).progress == 0);
                continue;
            }
            if (player.ticksExisted < 10 ||''')
server = server.replace('                    new File("complete").createNewFile();', '''                    if (pairTicks < 1200) continue;
                    check(deliveries == 2 && rivalOffers == 1 && equipped);
                    verifyPaid(server, player, team);
                    long[] sorted = java.util.Arrays.copyOf(times, pairTicks);
                    java.util.Arrays.sort(sorted);
                    System.out.println("PAIR_OK ticks=" + pairTicks + " p50_ns=" + sorted[pairTicks/2] + " p95_ns=" + sorted[pairTicks*95/100]
                            + " p99_ns=" + sorted[pairTicks*99/100] + " max_ns=" + sorted[pairTicks-1]);
                    new File("complete").createNewFile();''')
(work / 'RepairServer.java').write_text(server)
