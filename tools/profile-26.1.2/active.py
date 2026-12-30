"""Derive an isolated active-order profile without changing the original packet trials."""
import os, shutil, subprocess, sys, tempfile
from pathlib import Path
base = Path(__file__).resolve().parents[2]
v = sys.argv[1]
assert v in ('1.21.1','26.1.2')
pack = Path(sys.argv[2]).resolve(strict=True)
root = Path(tempfile.mkdtemp())
print(root, flush=True)
for name in ('gradle','gradlew','gradle.properties','settings.gradle','LICENSE','neoforge-'+v):
    (root/name).symlink_to(base/name)
work = root/'tools'/('packet-load-'+v)
profile = base/'tools'/('profile-'+v)
shutil.copytree(base/'tools'/work.name,work)
shutil.copy2(profile/'Orders.java',work)
os.chdir(work)
os.environ['WEFT_PACK'] = str(pack)
if v == '26.1.2':
    (work.parent/'load-26.1.2').symlink_to(base/'tools/load-26.1.2')
    p = Path('prepare.sh')
    p.write_text(p.read_text().replace('cd "$root"', """echo 'dependencies { compileOnly fileTree(dir: System.getenv("WEFT_PACK"), include: ["*.jar"]) }' >> "$root/build.gradle"
cd "$root" """))
else:
    for part in ('connected.patch','transport.patch'):
        subprocess.run(['patch','Loopback.java',str(profile/part)],check=True)
p = Path('Loopback.java')
s = p.read_text()
def edit(a,b):
    global s
    assert s.count(a) == 1, a
    s = s.replace(a,b)
edit('int trial, time = -1;', 'int trial, time = -1; Orders orders; Task job;')
if v == '26.1.2':
    edit('LENGTH = 260','LENGTH = 800')
    edit('file.markDirty();','''job = TaskTypes.TYPES.get(Identifier.parse("questweft_refined_storage:completed_job")).create(0x752004, quest);
        var config = new Json5Object();
        config.addProperty("count", 50);
        config.addProperty("scope", "LINKED");
        job.readData(config, level.registryAccess());
        job.onCreated();
        file.markDirty();''')
    edit('System.out.println("METER_START', '''level.setBlockAndUpdate(controller.east(), BuiltInRegistries.BLOCK.getValue(
                    Identifier.parse("refinedstorage:disk_drive")).defaultBlockState());
            System.out.println("METER_START''')
    edit('start = meter.snapshot();','orders = new Orders(level, controller.east(), device, player, LENGTH); start = meter.snapshot();')
    edit('if (time >= WARM && time <', 'if (time >= WARM && time <= WARM + LENGTH) orders.tick(time - WARM, trial); if (time >= WARM && time <')
    edit('var delta = meter.snapshot()', 'orders.verify(trial, mode, team.getProgress(job), 0); orders = null; var delta = meter.snapshot()')
    edit('team.setProgress(production, 0);','team.setProgress(job, 0); team.setProgress(production, 0);')
    edit('List.of(device, controller, furnace)', 'List.of(device, controller.east(), controller, furnace)')
else:
    edit('for (var team : data) test.assertTrue(!state.hasSamples', 'Orders.report(trial); for (var team : data) test.assertTrue(!state.hasSamples')
    edit('LENGTH = 440','LENGTH = 900')
    edit('run.shipment =', 'run.job = run.task(0x752083, "questweft_refined_storage:completed_job", ""); run.shipment =')
    edit('put(level, disk, "refinedstorage:disk_drive");','put(level, disk, "refinedstorage:disk_drive"); put(level, disk.above(), "refinedstorage:autocrafter");')
    edit('if (teams > 0) {','if (teams > 0) { test.assertTrue(state.add(data[0].getTeamId(), level.getBlockEntity(disk.above())), "Crafter");')
    edit('if (time == WARM) {','''if (time == WARM) orders = new Orders(level, disk, disk.above(), players[0], LENGTH);
            if (time >= WARM) orders.tick(time-WARM, trial);
            if (time == WARM + 100) {
                long started = System.nanoTime();
                server.saveEverything(true, true, true);
                System.out.printf("METER_SAVE %d ns=%d%n", trial, System.nanoTime()-started);
            }
            if (time == WARM) {''')
    edit('Files.deleteIfExists(ROOT.resolve("hover"));','orders.verify(trial, mode, data[0].getProgress(job), data[1].getProgress(job)); orders.retire(); orders = null; Files.deleteIfExists(ROOT.resolve("hover"));')
    edit('disk, disk.east(), pipe.above()', 'disk.above(), disk, disk.east(), pipe.above()')
    edit('timings[219], timings[417], timings[435], timings[439]', 'timings[449], timings[854], timings[890], timings[899]')
p.write_text(s)
with (root/'prepare.log').open('w') as stream:
    subprocess.run(['bash','prepare.sh',*([str(pack)] if v=='1.21.1' else []),'--offline','-Dorg.gradle.jvmargs=-Xmx1350m'],stdout=stream,stderr=subprocess.STDOUT,check=True)
project=(root/'prepare.log').read_text().splitlines()[0]
if '--prepare' in sys.argv:
    print(project,flush=True)
    sys.exit(0)
subprocess.run([sys.executable,'run.py',project,str(pack)],check=True)
