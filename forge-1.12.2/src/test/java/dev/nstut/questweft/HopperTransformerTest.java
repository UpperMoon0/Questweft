package dev.nstut.questweft;

import dev.nstut.questweft.coremod.HopperTransformer;
import org.junit.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import static org.junit.Assert.*;

public class HopperTransformerTest {
    @Test public void wrapsMappedVanillaPushExactlyOnce() throws Exception {
        String name = "net.minecraft.tileentity.TileEntityHopper";
        byte[] original = com.google.common.io.ByteStreams.toByteArray(getClass()
                .getResourceAsStream("/" + name.replace('.', '/') + ".class"));
        HopperTransformer transformer = new HopperTransformer();
        assertSame(original, transformer.transform(name, "other", original));
        byte[] result = transformer.transform(name, name, original);
        assertNotSame(original, result);
        assertSame(result, transformer.transform(name, name, result));
        ClassNode type = new ClassNode();
        new ClassReader(result).accept(type, 0);
        int calls = 0;
        for (MethodNode method : type.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("begin")
                        && ((MethodInsnNode) insn).owner.endsWith("/HopperCommit")) calls++;
            }
        }
        assertEquals(1, calls);
    }
}
