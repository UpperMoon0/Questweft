package dev.nstut.questweft;

import dev.nstut.questweft.coremod.EditorTransformer;
import java.io.InputStream;
import org.junit.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import static org.junit.Assert.*;

public class EditorDraftTest {
    @Test public void validateSidesWithoutTouchingWorld() {
        assertFalse(EditorDraft.problem("questweft:items", "minecraft:bread@wrong").isEmpty());
        assertTrue(EditorDraft.problem("questweft:energy", "@up").isEmpty());
        assertFalse(EditorDraft.problem("questweft:energy", "minecraft:bread").isEmpty());
        assertFalse(EditorDraft.problem("questweft:infrastructure", "minecraft:stone@north").isEmpty());
        assertTrue(EditorDraft.problem("example:custom", "ignore@literal").isEmpty());
    }

    @Test public void pinnedNativeEditorGuardsBothSavePathsAndSkipsCancelledSubmissions() throws Exception {
        String name = "com.feed_the_beast.ftblib.lib.gui.misc.GuiEditConfig";
        EditorTransformer transformer = new EditorTransformer();
        try (InputStream in = getClass().getResourceAsStream("/" + name.replace('.', '/') + ".class")) {
            byte[] original = com.google.common.io.ByteStreams.toByteArray(in);
            byte[] bytes = transformer.transform(name, name, original);
            assertArrayEquals(bytes, transformer.transform(name, name, bytes));
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            int hooks = 0;
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode i : m.instructions.toArray()) {
                    if (!(i instanceof MethodInsnNode)) continue;
                    MethodInsnNode call = (MethodInsnNode) i;
                    if (!call.owner.equals("dev/nstut/questweft/EditorDraft")) continue;
                    assertTrue(m.name.equals("onClosed") || m.name.equals("getTitle") || m.name.equals("onClosedByKey") || m.name.equals("lambda$new$1"));
                    hooks++;
                }
            }
            assertEquals(4, hooks);
        }
    }
}
