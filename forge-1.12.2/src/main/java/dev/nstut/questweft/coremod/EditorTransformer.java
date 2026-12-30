package dev.nstut.questweft.coremod;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** FTBLib 5.4.7.2 saves on both the accept button and the close key. Cancel must not submit a new task. */
public final class EditorTransformer implements IClassTransformer, Opcodes {
    private static final String GUI = "com.feed_the_beast.ftblib.lib.gui.misc.GuiEditConfig";
    private static final String GROUP = "Lcom/feed_the_beast/ftblib/lib/config/ConfigGroup;";
    private static final String HOOK = "dev/nstut/questweft/EditorDraft";

    @Override public byte[] transform(String name, String mapped, byte[] bytes) {
        if (!GUI.equals(mapped) || bytes == null) return bytes;
        ClassNode type = new ClassNode();
        new ClassReader(bytes).accept(type, 0);
        int hooks = 0;
        for (MethodNode method : type.methods) {
            boolean key = method.name.equals("onClosedByKey") && method.desc.equals("(I)Z");
            boolean button = method.name.equals("lambda$new$1") && method.desc.endsWith("MouseButton;)V");
            boolean title = method.name.equals("getTitle") && method.desc.equals("()Ljava/lang/String;");
            boolean close = method.name.equals("onClosed") && method.desc.equals("()V");
            if (!key && !button && !title && !close) continue;
            for (AbstractInsnNode node : method.instructions.toArray())
                if (node instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) node).owner)) return bytes;
            InsnList code = new InsnList();
            code.add(new VarInsnNode(ALOAD, 0));
            code.add(new FieldInsnNode(GETFIELD, type.name, "group", GROUP));
            if (close) {
                // Only the cancel path deserializes the original values. Preserve that
                // restoration and the normal callback for all unrelated FTBLib users.
                MethodInsnNode restore = null;
                for (AbstractInsnNode node : method.instructions.toArray()) {
                    if (node instanceof MethodInsnNode && ((MethodInsnNode)node).name.equals("deserializeNBT"))
                        restore = (MethodInsnNode)node;
                }
                if (restore == null || !(restore.getNext() instanceof LabelNode)) return bytes;
                code.add(new MethodInsnNode(INVOKESTATIC, HOOK, "cancelled", "(" + GROUP + ")Z", false));
                code.add(new JumpInsnNode(IFEQ, (LabelNode)restore.getNext()));
                code.add(new InsnNode(RETURN));
                method.instructions.insert(restore, code);
            } else if (title) {
                code.add(new MethodInsnNode(INVOKESTATIC, HOOK, "title",
                        "(Ljava/lang/String;" + GROUP + ")Ljava/lang/String;", false));
                method.instructions.insertBefore(method.instructions.getLast().getOpcode() == ARETURN
                        ? method.instructions.getLast() : findReturn(method), code);
            } else {
                code.add(new MethodInsnNode(INVOKESTATIC, HOOK, "valid", "(" + GROUP + ")Z", false));
                LabelNode save = new LabelNode();
                code.add(new JumpInsnNode(IFNE, save));
                if (key) code.add(new InsnNode(ICONST_0));
                code.add(new InsnNode(key ? IRETURN : RETURN));
                code.add(save);
                code.add(new FrameNode(F_SAME, 0, null, 0, null));
                method.instructions.insert(code);
            }
            hooks++;
        }
        if (hooks != 4) return bytes;
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        type.accept(writer);
        return writer.toByteArray();
    }

    private static AbstractInsnNode findReturn(MethodNode method) {
        for (AbstractInsnNode node : method.instructions.toArray()) if (node.getOpcode() == ARETURN) return node;
        throw new IllegalStateException("Missing FTBLib editor title");
    }
}
