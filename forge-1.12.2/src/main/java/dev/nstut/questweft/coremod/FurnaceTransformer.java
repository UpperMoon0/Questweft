package dev.nstut.questweft.coremod;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Wrap only the vanilla smelt entry point. Preserve the original code and stack frames. */
public final class FurnaceTransformer implements IClassTransformer, Opcodes {
    private static final String HOOK = "dev/nstut/questweft/LegacyFurnace";
    private static final String ORIGINAL = "questweft$smelt";

    @Override public byte[] transform(String name, String mapped, byte[] bytes) {
        if (!"net.minecraft.tileentity.TileEntityFurnace".equals(mapped) || bytes == null) return bytes;
        ClassNode type = new ClassNode();
        new ClassReader(bytes).accept(type, 0);
        for (MethodNode method : type.methods) if (method.name.equals(ORIGINAL)) return bytes;
        for (MethodNode method : type.methods) {
            if (!method.desc.equals("()V") || !(method.name.equals("smeltItem")
                    || method.name.equals("func_145949_j"))) continue;
            MethodNode wrapper = new MethodNode(method.access, method.name, "()V", null, null);
            method.name = ORIGINAL;
            method.access = ACC_PRIVATE | ACC_SYNTHETIC;
            wrapper.visitCode();
            wrapper.visitTypeInsn(NEW, HOOK);
            wrapper.visitInsn(DUP);
            wrapper.visitVarInsn(ALOAD, 0);
            wrapper.visitMethodInsn(INVOKESPECIAL, HOOK, "<init>", "(L" + type.name + ";)V", false);
            wrapper.visitVarInsn(ALOAD, 0);
            wrapper.visitMethodInsn(INVOKESPECIAL, type.name, ORIGINAL, "()V", false);
            wrapper.visitMethodInsn(INVOKEVIRTUAL, HOOK, "commit", "()V", false);
            wrapper.visitInsn(RETURN);
            wrapper.visitMaxs(3, 1);
            wrapper.visitEnd();
            type.methods.add(wrapper);
            ClassWriter writer = new ClassWriter(0);
            type.accept(writer);
            return writer.toByteArray();
        }
        return bytes;
    }
}
