package dev.nstut.questweft;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SelectionTest {
    @Test void inventoryDimensionsAreOptionalButMustParse() {
        for (var scope : java.util.List.of(Selection.Scope.PLAYER, Selection.Scope.TEAM)) {
            assertTrue(Selection.validDimension(scope, ""));
            assertTrue(Selection.validDimension(scope, "minecraft:overworld"));
            assertFalse(Selection.validDimension(scope, "Bad Dimension"));
            assertFalse(Selection.validDimension(scope, "overworld"));
        }
        assertFalse(Selection.validDimension(Selection.Scope.AREA, ""));
        assertFalse(Selection.validDimension(Selection.Scope.DIMENSION, ""));
    }

    @Test void json5SelectionRoundTrip() {
        var original = new Selection();
        original.scope = Selection.Scope.RADIUS;
        original.aggregation = Selection.Aggregate.HIGHEST;
        original.radius = 34;
        original.dimension = "minecraft:overworld";
        var json = new de.marhali.json5.Json5Object();
        original.write(json);
        var restored = new Selection();
        restored.read(json);
        assertEquals(original.scope, restored.scope);
        assertEquals(original.aggregation, restored.aggregation);
        assertEquals(original.radius, restored.radius);
        assertEquals(original.dimension, restored.dimension);
        json.addProperty("scope", "UNKNOWN");
        restored.read(json);
        assertEquals(Selection.Scope.INVALID, restored.scope);
    }

    @Test void reversedAreaAndNegativeChunks() {
        Selection s = new Selection();
        s.scope = Selection.Scope.AREA;
        s.corners = "-1, 70, -16 -17 60 -32";
        assertFalse(s.inside(new BlockPos(-1,70,-16), null));
        s.dimension = "minecraft:overworld";
        assertTrue(s.inside(new BlockPos(-1,70,-16), null));
        assertFalse(s.inside(new BlockPos(-18,60,-32), null));
        assertTrue(s.overlaps(Identifier.parse(s.dimension), -2, -2, null));
        assertFalse(s.overlaps(Identifier.parse(s.dimension), 0, -2, null));
        assertFalse(s.overlaps(Identifier.parse("minecraft:the_nether"), -2, -2, null));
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
