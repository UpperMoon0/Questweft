package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.ui.Widget;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.gui.quests.QuestScreen;
import dev.ftb.mods.ftbquests.gui.quests.TaskButton;
import dev.ftb.mods.ftbquests.net.SyncQuestsMessage;
import dev.ftb.mods.ftbquests.net.SyncTeamDataMessage;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.MainMenuScreen;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.tileentity.BarrelTileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.*;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.stream.Collectors;

/** Test source only. Run in the separate disposable project created by run.sh. */
@Mod.EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class LiveDiagnostics {
    private static final long STOCK = 0x161601, GRID = STOCK + 1, MATRIX = STOCK + 2, DRIVE = STOCK + 3;
    private static final String[] EXPECT = {
            "Complete the earlier", "Missing target", "Current 0 items", "Current 5 items",
            "Access blocked", "Current 5 items", "Target unloaded", "Current 12 items",
            "Current 2 items", "Current 12 items", "Network unavailable", "Current 1 network",
            "Structure unavailable", "Current 1", "Network unavailable", "Current 1 network"
    };

    private static volatile int phase, applied = -1, age;
    private static volatile boolean launched;
    private static int ticks, stable, last = -1;
    private static long showing;
    private static TeamData team, rival;
    private static Task prerequisite, stock;
    private static BlockPos pos, remote;
    private static BarrelTileEntity barrel;

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void block(ServerWorld level, BlockPos at, String id) {
        Block block = Registry.BLOCK.get(new ResourceLocation(id));
        check(block != Blocks.AIR, "Missing " + id);
        level.setBlockAndUpdate(at, block.defaultBlockState());
    }

    private static Task task(Chapter chapter, long id, String kind, String title, int goal) {
        Quest quest = new Quest(chapter);
        quest.id = id + 100;
        quest.title = title;
        quest.x = id - STOCK;
        quest.onCreated();
        Task task = TaskType.createTask(quest, kind);
        task.id = id;
        CompoundNBT tag = new CompoundNBT();
        tag.putLong("threshold", goal);
        tag.putInt("duration", 1200);
        tag.putInt("grace", 100);
        if (id == STOCK) tag.putString("filter", "minecraft:bread");
        task.readData(tag);
        task.onCreated();
        return task;
    }

    private static void setup(ServerWorld level) {
        ServerPlayerEntity player = level.players().get(0);
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        team = file.getData(player);
        rival = file.getData(UUID.nameUUIDFromBytes("OfflinePlayer:WeftB".getBytes(StandardCharsets.UTF_8)));
        check(!player.hasPermissions(2) && !team.uuid.equals(rival.uuid), "Expected separate non-op");
        Chapter chapter = new Chapter(file, file.defaultChapterGroup);
        chapter.id = STOCK + 500;
        chapter.title = "Factory";
        chapter.onCreated();
        prerequisite = task(chapter, STOCK - 1, "questweft:item_production", "First batch", 1);
        stock = task(chapter, STOCK, "questweft:items", "Bakery stock", 10);
        stock.quest.dependencies.add(prerequisite.quest);
        task(chapter, GRID, "questweft_refined_storage:online", "Storage network", 1);
        task(chapter, MATRIX, "questweft_mekanism:matrix_formed", "Induction matrix", 1);
        task(chapter, DRIVE, "questweft_ae2:online", "ME drive", 1);
        file.refreshIDMap();
        file.clearCachedData();
        new SyncQuestsMessage(file).sendTo(player);
        new SyncTeamDataMessage(team, true).sendTo(player);
        pos = player.blockPosition().above(8);
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        barrel = (BarrelTileEntity) level.getBlockEntity(pos);
        System.out.println("DIAG_LOGIN uuid=" + player.getUUID() + " team=" + team.uuid + " rival=" + rival.uuid);
    }

    private static void matrix(ServerWorld level, BlockPos base) {
        for (int x = 0; x <= 3; x++) for (int y = 0; y <= 2; y++) for (int z = 0; z <= 2; z++) {
            if (x == 1 && y == 2 && z == 1) continue;
            String type = y != 1 || z != 1 ? "induction_casing" : x == 1 ? "basic_induction_cell"
                    : x == 2 ? "basic_induction_provider" : "induction_port";
            block(level, base.offset(x, y, z), "mekanism:" + type);
        }
    }

    @SubscribeEvent public static void server(TickEvent.WorldTickEvent event) {
        if (!launched || event.phase != TickEvent.Phase.END || !(event.world instanceof ServerWorld)
                || event.world.dimension() != World.OVERWORLD || event.world.players().isEmpty()) return;
        ServerWorld level = (ServerWorld) event.world;
        int step = phase;
        if (step == EXPECT.length) return;
        if (step == applied) {
            ++age;
            return;
        }
        Bindings bindings = Bindings.of(level.getServer());
        switch (step) {
            case 0: setup(level); break;
            case 1: team.setProgress(prerequisite, prerequisite.getMaxProgress()); break;
            case 2: check(bindings.bind(team.uuid, barrel), "Bind"); break;
            case 3: barrel.setItem(0, new ItemStack(Items.BREAD, 5)); break;
            case 4: bindings.placements.transfer(barrel, rival.uuid); break;
            case 5: bindings.placements.transfer(barrel, team.uuid); break;
            case 6:
                remote = pos.east(8192);
                level.getChunkAt(remote);
                level.setBlockAndUpdate(remote, Blocks.BARREL.defaultBlockState());
                check(bindings.bind(team.uuid, level.getBlockEntity(remote)), "Remote");
                break;
            case 7:
                check(level.getChunkSource().getChunkNow(remote.getX() >> 4, remote.getZ() >> 4) == null, "Re-loaded chunk");
                check(bindings.bind(team.uuid, barrel), "Repair");
                barrel.setItem(0, new ItemStack(Items.BREAD, 12));
                break;
            case 8: barrel.setItem(0, new ItemStack(Items.BREAD, 2)); break;
            case 9: barrel.setItem(0, new ItemStack(Items.BREAD, 12)); break;
            case 10:
                block(level, pos.east(2), "refinedstorage:crafter");
                check(bindings.bind(team.uuid, level.getBlockEntity(pos.east(2))), "Crafter");
                break;
            case 11: block(level, pos.east(3), "refinedstorage:creative_controller"); break;
            case 12:
                matrix(level, pos.south(3));
                check(bindings.bind(team.uuid, level.getBlockEntity(pos.south(4).above())), "Matrix");
                break;
            case 13: block(level, pos.south(4).east().above(2), "mekanism:induction_casing"); break;
            case 14:
                block(level, pos.west(3), "appliedenergistics2:drive");
                check(bindings.bind(team.uuid, level.getBlockEntity(pos.west(3))), "ME drive");
                break;
            case 15: block(level, pos.west(2), "appliedenergistics2:creative_energy_cell"); break;
        }
        check(rival.getProgress(stock) == 0, "Rival progress");
        System.out.println("DIAG_SERVER step=" + step + " progress=" + team.getProgress(stock));
        age = 0;
        applied = step;
    }

    @SuppressWarnings("unchecked")
    private static String tooltip(TaskButton button) throws Exception {
        TooltipList list = new TooltipList();
        button.addMouseOverText(list);
        Field lines = TooltipList.class.getDeclaredField("lines");
        lines.setAccessible(true);
        return ((List<ITextComponent>) lines.get(list)).stream().map(ITextComponent::getString)
                .collect(Collectors.joining(" / "));
    }

    @SubscribeEvent public static void client(TickEvent.ClientTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (!launched && mc.screen instanceof MainMenuScreen && ++ticks == 40) {
            launched = true;
            ticks = 0;
            net.minecraft.util.registry.DynamicRegistries.Impl regs = net.minecraft.util.registry.DynamicRegistries.builtin();
            Properties props = new Properties();
            props.setProperty("level-type", "flat");
            props.setProperty("level-seed", "1048576");
            props.setProperty("generate-structures", "false");
            mc.createLevel("diagnostics-" + System.currentTimeMillis(),
                    new WorldSettings("Diagnostics", GameType.SURVIVAL, false, Difficulty.PEACEFUL, false,
                            new GameRules(), net.minecraft.util.datafix.codec.DatapackCodec.DEFAULT),
                    regs, net.minecraft.world.gen.settings.DimensionGeneratorSettings.create(regs, props));
        }
        if (!launched) return;
        if (phase == EXPECT.length) {
            if (++ticks >= 30) {
                System.out.println("DIAG_PASS");
                mc.stop();
            }
            return;
        }
        if (phase != last) {
            last = phase;
            ticks = stable = 0;
        }
        if (++ticks > 900) throw new AssertionError("Timed out at " + phase);
        if (applied != phase || age < 12 || mc.player == null) return;
        ClientQuestFile file = ClientQuestFile.INSTANCE;
        long id = phase < 10 ? STOCK : phase < 12 ? GRID : phase < 14 ? MATRIX : DRIVE;
        if (file == null || file.self.isLocked() || file.getTask(id) == null) return;
        if (showing != id) {
            if (showing == 0) file.openQuestGui();
            file.questScreen.open(file.getTask(id).quest, true);
            showing = id;
            return;
        }
        QuestScreen screen = file.questScreen;
        for (Widget widget : screen.viewQuestPanel.panelTasks.widgets) {
            if (!(widget instanceof TaskButton) || ((TaskButton) widget).task.id != id) continue;
            TaskButton button = (TaskButton) widget;
            double scale = mc.getWindow().getGuiScale();
            if (GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_FALSE)
                GLFW.glfwFocusWindow(mc.getWindow().getWindow());
            GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), scale * (button.getX() + button.width / 2),
                    scale * (button.getY() + button.height / 2));
            String text = tooltip(button);
            if (ticks % 100 == 0) System.out.println("DIAG_WAIT " + phase + " hovered=" + button.isMouseOver() + " " + text);
            if (!button.isMouseOver() || !text.contains(EXPECT[phase])) { stable = 0; return; }
            if (++stable >= 7) {
                System.out.println("DIAG_VIEW " + phase + " " + text);
                String name = "diagnostic-" + phase + ".png";
                net.minecraft.util.ScreenShotHelper.grab(mc.gameDirectory, name,
                        mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.getMainRenderTarget(),
                        message -> System.out.println("DIAG_CAPTURE " + message.getString()));
                ticks = 0;
                ++phase;
            }
            return;
        }
        if (ticks % 100 == 0) System.out.println("DIAG_WAIT no task widget " + phase);
    }
}
