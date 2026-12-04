package com.grocerypos.observer;

import com.grocerypos.model.Product;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StockChangeNotifierTest {

    @Test
    void alertsWhenStockIsAtOrBelowReorderLevel() {
        Product product = new Product();
        product.setStockQuantity(3);
        product.setReorderLevel(3);

        assertTrue(StockChangeNotifier.shouldAlert(product));
    }

    @Test
    void alertsWhenStockIsZeroWithoutAReorderLevel() {
        Product product = new Product();
        product.setStockQuantity(0);

        assertTrue(StockChangeNotifier.shouldAlert(product));
    }

    @Test
    void doesNotAlertWhenStockIsAboveReorderLevel() {
        Product product = new Product();
        product.setStockQuantity(4);
        product.setReorderLevel(3);

        assertFalse(StockChangeNotifier.shouldAlert(product));
    }
}
