package dev.nstut.questweft;

import dev.nstut.questweft.coremod.SharedClaimTransformer;
import java.io.InputStream;
import org.junit.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import static org.junit.Assert.*;

public class SharedClaimTransformerTest {
    private static final String DATA = "com/feed_the_beast/ftbquests/util/ServerQuestData";
    private static final String HOOK = "dev/nstut/questweft/SharedClaims";
    private static final String REWARD = "com/feed_the_beast/ftbquests/quest/reward/Reward";
    private static final String ARGS = "Lnet/minecraft/entity/player/EntityPlayerMP;L" + REWARD + ";Z)V";

    @Test public void pinnedFtbClaimCanOnlyReachPayoutThroughGuard() throws Exception {
        String name = DATA.replace('/', '.');
        byte[] original;
        try (InputStream in = getClass().getResourceAsStream("/" + DATA + ".class")) {
            assertNotNull(in);
            original = com.google.common.io.ByteStreams.toByteArray(in);
        }
        SharedClaimTransformer transformer = new SharedClaimTransformer();
        assertSame(original, transformer.transform("other", "other", original));
        byte[] result = transformer.transform(name, name, original);
        assertNotSame(original, result);
        assertArrayEquals(result, transformer.transform(name, name, result));

        ClassNode type = new ClassNode();
        new ClassReader(result).accept(type, 0);
        assertTrue(type.interfaces.contains(HOOK + "$Original"));
        int guards = 0, claims = 0, payouts = 0;
        for (MethodNode method : type.methods) {
            if (!method.name.equals("claimReward") && !method.name.equals("questweft$claim")) continue;
            assertEquals("(" + ARGS, method.desc);
            assertTrue((method.access & Opcodes.ACC_PUBLIC) != 0);
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode) insn;
                if (method.name.equals("claimReward")) {
                    assertEquals(Opcodes.INVOKESTATIC, call.getOpcode());
                    assertEquals(HOOK, call.owner);
                    assertEquals("run", call.name);
                    assertEquals("(L" + DATA + ";" + ARGS, call.desc);
                    guards++;
                } else {
                    if (DATA.equals(call.owner) && call.name.equals("setRewardClaimed")) claims++;
                    if (REWARD.equals(call.owner) && call.name.equals("claim")) payouts++;
                }
            }
        }
        assertEquals(1, guards);
        assertEquals(1, claims);
        assertEquals(1, payouts);
    }
}
