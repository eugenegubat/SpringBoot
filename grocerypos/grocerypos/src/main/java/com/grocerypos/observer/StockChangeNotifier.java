package com.grocerypos.observer;

import com.grocerypos.model.Product;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
public class StockChangeNotifier {

    private static final System.Logger LOGGER = System.getLogger(StockChangeNotifier.class.getName());

    public void notifyStockChanged(Product product, int previousStock, String source) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            // Wait until the database update succeeds so rolled-back changes do not raise alerts.
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    logLowStockIfNeeded(product, previousStock, source);
                }
            });
            return;
        }
        logLowStockIfNeeded(product, previousStock, source);
    }

    static boolean shouldAlert(Product product) {
        return product.isLowStock();
    }

    private void logLowStockIfNeeded(Product product, int previousStock, String source) {
        if (shouldAlert(product)) {
            LOGGER.log(System.Logger.Level.WARNING,
                    "Low-stock alert: {0} (product ID {1}) has {2} in stock; reorder level is {3}. Source: {4}. Previous stock: {5}.",
                    product.getName(),
                    product.getId(),
                    product.getStockQuantity(),
                    product.getReorderLevel(),
                    source,
                    previousStock);
        }
    }
}
