package dev.nstut.questweft;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import org.junit.Test;
import static org.junit.Assert.*;

public class BindingsTest {
    @Test public void transferInvalidatesStaleLinkAndDuplicateTokensExpire() {
        Short old = 3, current = 4;
        assertNull(Bindings.validLink(current, old));
        assertEquals(current, Bindings.validLink(current, current));
        assertEquals(old, Bindings.validLink(null, old));
        Bindings state = new Bindings("questweft");
        net.minecraft.util.ResourceLocation id = new net.minecraft.util.ResourceLocation("questweft:test");
        Object operation = new Object();
        assertTrue(state.first(5, id, operation, (short) 1, false));
        assertFalse(state.first(5, id, operation, (short) 1, false));
        assertTrue(state.first(5, id, new Object(), (short) 1, false));
        assertTrue(state.first(6, id, operation, (short) 1, false));
    }

    @Test public void claimsOverridePlacementAndPlacerCanTransferAnUnclaimedMachine() {
        short a = 2, b = 3;
        assertFalse(Bindings.authorized(a, b, a, true, true));
        assertTrue(Bindings.authorized(b, b, a, false, false));
        assertTrue(Bindings.authorized(b, null, a, true, false));
        assertFalse(Bindings.authorized(b, null, a, false, true));
        assertTrue(Bindings.authorized(b, null, null, false, true));
        assertFalse(Bindings.authorized(b, null, null, false, false));
    }

    @Test public void persistedLinksRemainIsolatedAfterReloadAndDeletion() {
        NBTTagCompound world = new NBTTagCompound();
        world.setInteger("schema", 1);
        NBTTagList links = new NBTTagList();
        for (short id = 4; id < 6; id++) {
            NBTTagCompound target = new NBTTagCompound();
            target.setShort("team", id);
            target.setString("block", "minecraft:chest");
            target.setInteger("dim", -1);
            target.setLong("pos", new BlockPos(-100, 64, id).toLong());
            links.appendTag(target);
        }
        world.setTag("links", links);
        Bindings first = new Bindings("questweft");
        first.readFromNBT(world);
        assertNotNull(first.get((short) 4));
        first.unbind((short) 4);
        assertTrue(first.isDirty());
        Bindings next = new Bindings("questweft");
        next.readFromNBT(first.writeToNBT(new NBTTagCompound()));
        assertNull(next.get((short) 4));
        Bindings.Target retained = next.get((short) 5);
        assertEquals(new BlockPos(-100, 64, 5), retained.pos);
        assertEquals(-1, retained.dimension);
        assertEquals("minecraft:chest", retained.block);
    }

    @Test public void remoteBackingsNeedAnUnambiguousCurrentLinkOrClaim() {
        Bindings state = new Bindings("questweft");
        short owner = 501, rival = 502;
        Bindings.Target box = new Bindings.Target(0, BlockPos.ORIGIN, "minecraft:chest");
        Bindings.Target changed = new Bindings.Target(0, box.pos, "minecraft:dropper");
        assertFalse(state.ownsBacking(owner, box, null));
        assertTrue(state.ownsBacking(owner, box, owner));
        assertFalse(state.ownsBacking(owner, box, rival));
        assertTrue(state.add(owner, box));
        assertTrue(state.ownsBacking(owner, box, null));
        assertFalse(state.ownsBacking(owner, changed, null));
        assertFalse(state.ownsBacking(owner, changed, owner));
        assertFalse(state.ownsBacking(rival, box, rival));
        assertFalse(state.ownsBacking(rival, box, null));
        assertFalse(state.ownsBacking(owner, box, rival));
        state.unbind(owner);
        assertTrue(state.ownsBacking(rival, changed, rival));
    }

    @Test(expected = IllegalArgumentException.class)
    public void unknownFormatsCannotBeParsedAsEmptyWorlds() {
        new Bindings("questweft").readFromNBT(new NBTTagCompound());
    }
}
