package dev.nstut.questweft;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MissingProviderTaskTest {
    @Test void retainMeasurementLimit() {
        var tag = new CompoundTag();
        assertEquals(Long.MAX_VALUE, MissingProviderTask.limit(tag));
        tag.putLong("threshold", 33);
        assertEquals(33, MissingProviderTask.limit(tag));
        tag.putString("comparison", "EXACT");
        assertEquals(1, MissingProviderTask.limit(tag));
        tag.putInt("duration", 1200);
        assertEquals(1200, MissingProviderTask.limit(tag));
    }

    @Test void retainBatchesAndSustainedProcessingOffset() {
        var tag = new CompoundTag();
        tag.putLong("count", 16);
        assertEquals(16, MissingProviderTask.limit(tag));
        tag.putInt("batches", 4);
        assertEquals(64, MissingProviderTask.limit(tag));
        tag.putLong("count", 0);
        assertEquals(4, MissingProviderTask.limit(tag));
        tag.putInt("sustain", 1200);
        assertEquals(1201, MissingProviderTask.limit(tag));
    }
}
