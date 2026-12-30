package dev.nstut.questweft;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SelectionTest {
    @Test void inventoryDimensionsAreOptionalButMustParse() {
        for (Selection.Scope scope : new Selection.Scope[]{Selection.Scope.PLAYER, Selection.Scope.TEAM}) {
            assertTrue(Selection.validDimension(scope, ""));
            assertTrue(Selection.validDimension(scope, "minecraft:overworld"));
            assertFalse(Selection.validDimension(scope, "Bad Dimension"));
            assertFalse(Selection.validDimension(scope, "overworld"));
            assertFalse(Selection.validDimension(scope, "minecraft:"));
        }
        assertFalse(Selection.validDimension(Selection.Scope.AREA, ""));
        assertFalse(Selection.validDimension(Selection.Scope.DIMENSION, ""));
    }

    @Test void reversedAreaAndNegativeChunks() {
        Selection s = new Selection();
        s.scope = Selection.Scope.AREA;
        s.corners = "-1, 70, -16 -17 60 -32";
        assertFalse(s.inside(new BlockPos(-1,70,-16), null));
        s.dimension = "minecraft:overworld";
        assertTrue(s.inside(new BlockPos(-1,70,-16), null));
        assertFalse(s.inside(new BlockPos(-18,60,-32), null));
        assertTrue(s.overlaps(new ResourceLocation(s.dimension), -2, -2, null));
        assertFalse(s.overlaps(new ResourceLocation(s.dimension), 0, -2, null));
        assertFalse(s.overlaps(new ResourceLocation("minecraft:the_nether"), -2, -2, null));
        s.corners = "invalid";
        assertFalse(s.inside(new BlockPos(-1,70,-16), null));
    }

    @Test void radiusIsSphericalAndBounded() {
        Selection s = new Selection();
        s.scope = Selection.Scope.RADIUS;
        s.radius = 5;
        assertTrue(s.inside(new BlockPos(3,4,0), BlockPos.ZERO));
        assertFalse(s.inside(new BlockPos(3,4,1), BlockPos.ZERO));
        s.radius = 257;
        assertFalse(s.inside(BlockPos.ZERO, BlockPos.ZERO));
    }

    @Test void aggregateDoesNotWrap() {
        Selection s = new Selection();
        assertEquals(Long.MAX_VALUE, s.combine(Long.MAX_VALUE, 1));
        s.aggregation = Selection.Aggregate.LOWEST;
        assertEquals(0, s.combine(0, Long.MAX_VALUE));
        s.aggregation = Selection.Aggregate.HIGHEST;
        assertEquals(42, s.combine(42, 0));
    }
}
