package dev.nstut.questweft.coremod;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Hook the private boolean push method. Preserve its return value for vanilla cooldown handling. */
public final class HopperTransformer implements IClassTransformer, Opcodes {
    private static final String HOOK = "dev/nstut/questweft/HopperCommit";

    @Override public byte[] transform(String name, String mapped, byte[] bytes) {
        if (!"net.minecraft.tileentity.TileEntityHopper".equals(mapped) || bytes == null) return bytes;
        ClassNode type = new ClassNode();
        new ClassReader(bytes).accept(type, 0);
        for (MethodNode method : type.methods) {
            if (!method.desc.equals("()Z") || !(method.name.equals("transferItemsOut")
                    || method.name.equals("func_145883_k"))) continue;
            for (AbstractInsnNode node : method.instructions.toArray()) {
                if (node instanceof MethodInsnNode && ((MethodInsnNode) node).owner.equals(HOOK)) return bytes;
            }
            InsnList begin = new InsnList();
            begin.add(new VarInsnNode(ALOAD, 0));
            begin.add(new MethodInsnNode(INVOKESTATIC, HOOK, "begin", "(L" + type.name + ";)V", false));
            method.instructions.insert(begin);
            for (AbstractInsnNode node : method.instructions.toArray()) {
                if (node.getOpcode() != IRETURN) continue;
                InsnList exit = new InsnList();
                exit.add(new VarInsnNode(ALOAD, 0));
                exit.add(new InsnNode(SWAP));
                exit.add(new MethodInsnNode(INVOKESTATIC, HOOK, "finish", "(L" + type.name + ";Z)Z", false));
                method.instructions.insertBefore(node, exit);
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            type.accept(writer);
            return writer.toByteArray();
        }
        return bytes;
    }
}
