package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import dev.nstut.questweft.api.StockIdentity;
import static dev.nstut.questweft.StockViews.Result.*;

public class StockViewsTest {
    @Test public void equalButIndependentInventoriesStaySeparate() {
        StockViews views = new StockViews();
        Object a = new String("same"), b = new String("same");
        assertEquals(FIRST, views.observe(a, 17));
        assertEquals(FIRST, views.observe(b, 17));
        assertEquals(DUPLICATE, views.observe(a, 17));
        assertEquals(CONFLICT, views.observe(a, 16));
        assertEquals(CONFLICT, views.observe(null, 0));
        assertEquals(FIRST, new StockViews().observe(a, 16));
    }

    @Test public void proxiesShareOnlyTheirLiveBacking() {
        class Proxy { Object inventory; }
        StockIdentity.register(Proxy.class, (p, view) -> p.inventory);
        Proxy a = new Proxy(), b = new Proxy();
        StockViews views = new StockViews();
        a.inventory = b.inventory = new Object();
        assertEquals(FIRST, views.observe(StockIdentity.resolve(a, new Object()), 1000));
        assertEquals(DUPLICATE, views.observe(StockIdentity.resolve(b, new Object()), 1000));
        b.inventory = new Object();
        assertEquals(FIRST, views.observe(StockIdentity.resolve(b, new Object()), 1000));
        b.inventory = null;
        assertNull(StockIdentity.resolve(b, new Object()));
        assertNull(StockIdentity.resolve(a, null));
    }
}
