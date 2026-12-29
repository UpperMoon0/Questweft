package dev.nstut.questweft;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import org.junit.Test;
import static org.junit.Assert.*;

public class SelectionTest {
    private static Bindings.Target target(int dim, int x) {
        return new Bindings.Target(dim, new BlockPos(x, 64, 0), "minecraft:chest");
    }

    @Test public void orderOwnershipLimitAndReleaseSurviveReload() {
        Bindings links = new Bindings("test");
        short a = 1, b = 2;
        for (int i = 0; i < 256; i++) assertTrue(links.add(a, target(0, i)));
        assertFalse(links.add(a, target(0, 256)));
        assertFalse(links.add(b, target(0, 0)));
        assertTrue(links.add(b, target(-1, 0)));
        Bindings next = new Bindings("test");
        next.readFromNBT(links.writeToNBT(new NBTTagCompound()));
        assertEquals(256, next.all(a).size());
        assertEquals(0, next.get(a).pos.getX());
        next.release(0, target(0, 0).pos);
        assertEquals(1, next.get(a).pos.getX());
        assertTrue(next.add(b, target(0, 0)));
        assertEquals(2, next.all(b).size());
    }

    @Test public void scopeIncludesOnlyConfiguredCoordinates() {
        Selection selection = new Selection();
        Bindings.Target primary = target(-1, 10);
        assertTrue(selection.includes(primary, primary));
        assertFalse(selection.includes(primary, target(-1, 20)));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("scope", "RADIUS");
        tag.setInteger("radius", 10);
        selection.read(tag);
        assertTrue(selection.includes(primary, target(-1, 20)));
        assertFalse(selection.includes(primary, target(-1, 21)));
        assertFalse(selection.includes(primary, target(0, 10)));
        tag.setString("scope", "AREA");
        tag.setString("corners", "21 70 10 -2 60 -10");
        selection.read(tag);
        assertFalse(selection.includes(primary, target(-1, 20)));
        tag.setString("dimension", "-1");
        selection.read(tag);
        assertTrue(selection.includes(primary, target(-1, 21)));
        assertFalse(selection.includes(primary, target(-1, 22)));
        assertFalse(selection.includes(primary, target(0, 21)));
        tag.setString("corners", "invalid");
        selection.read(tag);
        assertFalse(selection.includes(primary, target(-1, 10)));
    }

    @Test public void inventoryScopesRoundTripWithoutSelectingMachines() {
        for (Selection.Scope scope : new Selection.Scope[]{Selection.Scope.PLAYER, Selection.Scope.TEAM}) {
            Selection selection = new Selection();
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("scope", scope.name());
            tag.setString("dimension", "0");
            selection.read(tag);
            assertEquals(scope.name(), selection.write(new NBTTagCompound()).getString("scope"));
            assertTrue(selection.matchesDimension(0));
            assertFalse(selection.matchesDimension(-1));
            assertFalse(selection.includes(target(0, 0), target(0, 1)));
        }
    }

    @Test public void claimScopeRetainsDimensionWithoutAnAnchor() {
        Selection selection = new Selection();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("scope", "CLAIMED");
        tag.setString("dimension", "-1");
        selection.read(tag);
        assertTrue(selection.includes(null, target(-1, 0)));
        assertFalse(selection.includes(null, target(0, 0)));
        assertEquals("CLAIMED", selection.write(new NBTTagCompound()).getString("scope"));
    }

    @Test public void aggregationHandlesZeroAndOverflow() {
        Selection selection = new Selection();
        assertEquals(Long.MAX_VALUE, selection.combine(Long.MAX_VALUE - 1, 33));
        selection.aggregation = Selection.Aggregate.LOWEST;
        assertEquals(0, selection.combine(5, 0));
        selection.aggregation = Selection.Aggregate.HIGHEST;
        assertEquals(5, selection.combine(5, 0));
        selection.aggregation = Selection.Aggregate.INVALID;
        assertEquals(-1, selection.combine(-1, 5));
    }

    @Test public void flagThresholdsRequireSeveralSourcesAndSum() {
        Selection selection = new Selection();
        assertTrue(dev.nstut.questweft.api.Objective.get("questweft:infrastructure").isFlag());
        assertFalse(dev.nstut.questweft.api.Objective.get("questweft:items").isFlag());
        assertFalse(selection.sumsMany());
        selection.scope = Selection.Scope.LINKED;
        assertTrue(selection.sumsMany());
        selection.aggregation = Selection.Aggregate.HIGHEST;
        assertFalse(selection.sumsMany());
    }

    @Test public void legacyScopeDraftRequiresUsableDimensionAndCorners() {
        Selection selection = new Selection();
        Bindings bindings = new Bindings("test");
        assertEquals("LINK", bindings.targetProblem((short)1, selection).name());
        bindings.add((short)1, target(0, 3));
        selection.dimension = "-1";
        assertEquals("DIMENSION", bindings.targetProblem((short)1, selection).name());
        selection.scope = Selection.Scope.AREA;
        for (String dim : new String[]{"", "minecraft:overworld", "02", "99999999999999"}) {
            selection.dimension = dim;
            assertTrue(selection.problem(false).contains("dimension"));
        }
        selection.dimension = "-1";
        assertTrue(selection.problem(false).contains("corners"));
        NBTTagCompound tag = selection.write(new NBTTagCompound());
        tag.setString("corners", "0 0 -1 20 255 30");
        selection.read(tag);
        assertTrue(selection.problem(false).isEmpty());
        selection.scope = Selection.Scope.PLAYER;
        assertTrue(selection.problem(true).isEmpty());
        assertFalse(selection.problem(false).isEmpty());
    }
}
