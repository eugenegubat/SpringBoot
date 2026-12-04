package com.grocerypos.service;

import com.grocerypos.dto.CheckoutRequest;
import com.grocerypos.dto.ReceiptItemResponse;
import com.grocerypos.dto.ReceiptResponse;
import com.grocerypos.model.Product;
import com.grocerypos.model.Sale;
import com.grocerypos.model.SaleItem;
import com.grocerypos.observer.StockChangeNotifier;
import com.grocerypos.repository.ProductRepository;
import com.grocerypos.repository.SaleRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CheckoutService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final DateTimeFormatter RECEIPT_TIMESTAMP = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final ProductRepository productRepository;
    private final SaleRepository saleRepository;
    private final StockChangeNotifier stockChangeNotifier;

    public CheckoutService(
            ProductRepository productRepository,
            SaleRepository saleRepository,
            StockChangeNotifier stockChangeNotifier) {
        this.productRepository = productRepository;
        this.saleRepository = saleRepository;
        this.stockChangeNotifier = stockChangeNotifier;
    }

    @Transactional
    public ReceiptResponse checkout(CheckoutRequest request, String cashierUsername) {
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new IllegalArgumentException("The order must contain at least one item.");
        }
        if (request.cashTendered() == null || request.cashTendered().signum() < 0) {
            throw new IllegalArgumentException("Cash tendered must be zero or greater.");
        }

        // Combine repeated cart rows and lock products in ID order to keep checkout predictable.
        Map<Long, Integer> quantitiesByProduct = new TreeMap<>();
        for (CheckoutRequest.ItemRequest item : request.items()) {
            if (item == null || item.productId() == null || item.productId() <= 0
                    || item.quantity() == null || item.quantity() <= 0) {
                throw new IllegalArgumentException("Each item must have a valid product ID and positive quantity.");
            }
            long productId = item.productId();
            int quantity = item.quantity();
            Integer currentQuantity = quantitiesByProduct.get(productId);
            try {
                quantitiesByProduct.put(
                        productId,
                        currentQuantity == null ? quantity : Math.addExact(currentQuantity, quantity));
            } catch (ArithmeticException exception) {
                throw new IllegalArgumentException("The requested quantity is too large.");
            }
        }

        List<Product> products = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : quantitiesByProduct.entrySet()) {
            Product product = productRepository.findByIdForUpdate(entry.getKey())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Product " + entry.getKey() + " no longer exists."));
            if (product.getStockQuantity() == null || product.getStockQuantity() < entry.getValue()) {
                throw new IllegalArgumentException(
                        "Insufficient stock for " + product.getName() + ". Available: "
                                + product.getStockQuantity() + ", requested: " + entry.getValue() + ".");
            }
            products.add(product);
        }

        BigDecimal totalAmount = ZERO;
        List<SaleItem> saleItems = new ArrayList<>();
        List<Integer> remainingStock = new ArrayList<>();
        List<Integer> previousStock = new ArrayList<>();
        // Calculate totals from current database prices, then deduct the validated quantities.
        for (Product product : products) {
            int quantity = quantitiesByProduct.get(product.getId());
            BigDecimal unitPrice = product.getPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(quantity))
                    .setScale(2, RoundingMode.HALF_UP);
            totalAmount = totalAmount.add(lineTotal).setScale(2, RoundingMode.HALF_UP);

            SaleItem saleItem = new SaleItem();
            saleItem.setProduct(product);
            saleItem.setProductName(product.getName());
            saleItem.setUnitPrice(unitPrice);
            saleItem.setQuantity(quantity);
            saleItem.setLineTotal(lineTotal);
            saleItems.add(saleItem);

            int currentStock = product.getStockQuantity();
            previousStock.add(currentStock);
            product.setStockQuantity(currentStock - quantity);
            remainingStock.add(product.getStockQuantity());
        }

        BigDecimal cashTendered = request.cashTendered().setScale(2, RoundingMode.HALF_UP);
        if (cashTendered.compareTo(totalAmount) < 0) {
            throw new IllegalArgumentException("Cash tendered is less than the order total.");
        }

        LocalDateTime createdAt = LocalDateTime.now();
        Sale sale = new Sale();
        sale.setReceiptNumber("RCP-" + UUID.randomUUID());
        sale.setCreatedAt(createdAt);
        sale.setCashierUsername(cashierUsername == null || cashierUsername.isBlank()
                ? "CASHIER" : cashierUsername);
        sale.setTotalAmount(totalAmount);
        sale.setCashTendered(cashTendered);
        // Change is the customer's tender minus the calculated order total.
        sale.setChangeAmount(cashTendered.subtract(totalAmount).setScale(2, RoundingMode.HALF_UP));

        for (SaleItem saleItem : saleItems) {
            sale.addItem(saleItem);
        }
        // Persist stock and sale together; low-stock alerts run only after this transaction commits.
        productRepository.saveAll(products);
        saleRepository.save(sale);
        for (int i = 0; i < products.size(); i++) {
            stockChangeNotifier.notifyStockChanged(products.get(i), previousStock.get(i), "checkout");
        }

        List<ReceiptItemResponse> receiptItems = new ArrayList<>();
        for (int i = 0; i < saleItems.size(); i++) {
            SaleItem item = saleItems.get(i);
            receiptItems.add(new ReceiptItemResponse(
                    item.getProduct().getId(),
                    item.getProductName(),
                    item.getUnitPrice(),
                    item.getQuantity(),
                    item.getLineTotal(),
                    remainingStock.get(i)));
        }

        return new ReceiptResponse(
                sale.getReceiptNumber(),
                createdAt.format(RECEIPT_TIMESTAMP),
                sale.getCashierUsername(),
                totalAmount,
                cashTendered,
                sale.getChangeAmount(),
                receiptItems);
    }
}
