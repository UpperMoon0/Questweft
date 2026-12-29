package dev.nstut.questweft.coremod;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Keep FTB's native claim bookkeeping and callbacks intact, including repeat resets. */
public final class SharedClaimTransformer implements IClassTransformer, Opcodes {
    private static final String HOOK = "dev/nstut/questweft/SharedClaims";
    private static final String ORIGINAL = "questweft$claim";
    private static final String DESC = "(Lnet/minecraft/entity/player/EntityPlayerMP;"
            + "Lcom/feed_the_beast/ftbquests/quest/reward/Reward;Z)V";

    @Override public byte[] transform(String name, String mapped, byte[] bytes) {
        if (!"com.feed_the_beast.ftbquests.util.ServerQuestData".equals(mapped) || bytes == null) return bytes;
        ClassNode type = new ClassNode();
        new ClassReader(bytes).accept(type, 0);
        if (type.interfaces.contains(HOOK + "$Original")) return bytes;
        for (MethodNode method : type.methods) {
            if (!method.name.equals("claimReward") || !method.desc.equals(DESC)) continue;
            type.interfaces.add(HOOK + "$Original");
            MethodNode wrapper = new MethodNode(method.access, method.name, DESC, null, null);
            method.name = ORIGINAL;
            method.access |= ACC_SYNTHETIC;
            wrapper.visitCode();
            wrapper.visitVarInsn(ALOAD, 0);
            wrapper.visitVarInsn(ALOAD, 1);
            wrapper.visitVarInsn(ALOAD, 2);
            wrapper.visitVarInsn(ILOAD, 3);
            wrapper.visitMethodInsn(INVOKESTATIC, HOOK, "run", "(L" + type.name + ";" + DESC.substring(1), false);
            wrapper.visitInsn(RETURN);
            wrapper.visitMaxs(4, 4);
            wrapper.visitEnd();
            type.methods.add(wrapper);
            ClassWriter writer = new ClassWriter(0);
            type.accept(writer);
            return writer.toByteArray();
        }
        throw new IllegalStateException("Unsupported FTB Quests claimReward signature");
    }
}
