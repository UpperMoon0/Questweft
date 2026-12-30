package dev.nstut.questweft;

import net.minecraft.util.ResourceLocation;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChainLinksTest {
    @Test public void oneOpeningAndOneFinalCreditCanCoexistWithLocalMetrics() {
        Bindings state = new Bindings("questweft");
        Object batch = new Object();
        ResourceLocation end = new ResourceLocation("questweft:chain_production");
        short team = 3;
        assertTrue(state.first(4, new ResourceLocation("questweft:item_production"), batch, team, false));
        assertFalse(ChainLinks.reserve(state, 4, batch, (short)4));
        assertTrue(ChainLinks.reserve(state, 4, batch, team));
        assertFalse(ChainLinks.reserve(state, 4, batch, team));
        assertFalse(state.first(4, end, batch, (short)4, false));
        assertTrue(state.first(4, end, batch, team, false));
        assertFalse(state.first(4, end, batch, team, false));
        assertTrue(ChainLinks.reserve(state, 5, batch, team));
    }

    @Test public void exclusivePaymentsCannotDoubleAsChains() {
        Bindings state = new Bindings("questweft");
        Object payment = new Object();
        short team = 1;
        assertTrue(state.first(2, new ResourceLocation("questweft:hand_in"), payment, team, true));
        assertFalse(ChainLinks.reserve(state, 2, payment, team));
        assertFalse(ChainLinks.reserve(state, 2, null, team));
        assertNull(ChainLinks.begin(null, payment, null, null));
    }
}
