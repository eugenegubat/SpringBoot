package com.grocerypos.service;

import com.grocerypos.dto.CheckoutRequest;
import com.grocerypos.dto.ReceiptItemResponse;
import com.grocerypos.dto.ReceiptResponse;
import com.grocerypos.model.CustomerType;
import com.grocerypos.model.LoyaltyMember;
import com.grocerypos.model.Product;
import com.grocerypos.model.Sale;
import com.grocerypos.model.SaleItem;
import com.grocerypos.observer.StockChangeNotifier;
import com.grocerypos.repository.ProductRepository;
import com.grocerypos.repository.LoyaltyMemberRepository;
import com.grocerypos.repository.SaleRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CheckoutService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal VAT_FACTOR = new BigDecimal("1.12");
    private static final BigDecimal DISCOUNT_RATE = new BigDecimal("0.20");
    private static final BigDecimal POINTS_PER_PESO = new BigDecimal("100");
    private static final DateTimeFormatter RECEIPT_TIMESTAMP = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final ProductRepository productRepository;
    private final LoyaltyMemberRepository loyaltyMemberRepository;
    private final SaleRepository saleRepository;
    private final StockChangeNotifier stockChangeNotifier;

    public CheckoutService(
            ProductRepository productRepository,
            LoyaltyMemberRepository loyaltyMemberRepository,
            SaleRepository saleRepository,
            StockChangeNotifier stockChangeNotifier) {
        this.productRepository = productRepository;
        this.loyaltyMemberRepository = loyaltyMemberRepository;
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

        CustomerType customerType = request.customerType() == null
                ? CustomerType.REGULAR : request.customerType();
        String idNumber = cleanInput(request.idNumber());
        String loyaltyCardNumber = normalizeCardNumber(request.loyaltyCardNumber());
        if (customerType == CustomerType.SENIOR_PWD && idNumber == null) {
            throw new IllegalArgumentException("An ID number is required for Senior Citizen / PWD transactions.");
        }
        BigDecimal requestedPointsRedeemed = request.pointsRedeemed() == null
                ? ZERO : request.pointsRedeemed();
        if (requestedPointsRedeemed.signum() < 0) {
            throw new IllegalArgumentException("Points redeemed must be zero or greater.");
        }
        if (requestedPointsRedeemed.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Points redeemed can have up to two decimal places.");
        }
        BigDecimal pointsRedeemed = ZERO;

        LoyaltyMember loyaltyMember = null;
        if (customerType == CustomerType.REGULAR && loyaltyCardNumber != null) {
            loyaltyMember = loyaltyMemberRepository.findByCardNumberForUpdate(loyaltyCardNumber)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Loyalty card not found. Please register the member first in Loyalty Members."));
        }

        // Shelf prices include VAT. Senior/PWD VAT exemption is applied before the 20% discount.
        BigDecimal vatableSales = totalAmount.divide(VAT_FACTOR, 2, RoundingMode.HALF_UP);
        BigDecimal vatAmount = totalAmount.subtract(vatableSales).setScale(2, RoundingMode.HALF_UP);
        BigDecimal discountAmount = ZERO;
        BigDecimal finalTotal = totalAmount;
        if (customerType == CustomerType.SENIOR_PWD) {
            vatAmount = ZERO;
            discountAmount = vatableSales.multiply(DISCOUNT_RATE).setScale(2, RoundingMode.HALF_UP);
            finalTotal = vatableSales.subtract(discountAmount).setScale(2, RoundingMode.HALF_UP);
        }
        if (requestedPointsRedeemed.signum() > 0) {
            if (customerType != CustomerType.REGULAR || loyaltyMember == null) {
                throw new IllegalArgumentException(
                        "Points can only be redeemed with a valid loyalty card on Regular transactions.");
            }
            BigDecimal availablePoints = loyaltyMember.getTotalPoints() == null
                    ? ZERO : loyaltyMember.getTotalPoints();
            if (requestedPointsRedeemed.compareTo(availablePoints) > 0) {
                throw new IllegalArgumentException("Points redeemed exceed the member's available points.");
            }
            if (requestedPointsRedeemed.compareTo(finalTotal) > 0) {
                throw new IllegalArgumentException("Points redeemed cannot exceed the order total.");
            }
            pointsRedeemed = requestedPointsRedeemed.setScale(2, RoundingMode.HALF_UP);
            finalTotal = finalTotal.subtract(pointsRedeemed).setScale(2, RoundingMode.HALF_UP);
        }
        String idOrCardNumber = customerType == CustomerType.SENIOR_PWD ? idNumber : loyaltyCardNumber;
        BigDecimal pointsEarned = loyaltyMember != null && pointsRedeemed.signum() == 0
                ? finalTotal.divide(POINTS_PER_PESO, 2, RoundingMode.HALF_UP)
                : ZERO;

        BigDecimal cashTendered = request.cashTendered().setScale(2, RoundingMode.HALF_UP);
        if (cashTendered.compareTo(finalTotal) < 0) {
            throw new IllegalArgumentException("Cash tendered is less than the order total.");
        }

        LocalDateTime createdAt = LocalDateTime.now();
        Sale sale = new Sale();
        sale.setReceiptNumber("RCP-" + UUID.randomUUID());
        sale.setCreatedAt(createdAt);
        sale.setCashierUsername(cashierUsername == null || cashierUsername.isBlank()
                ? "CASHIER" : cashierUsername);
        sale.setCustomerType(customerType);
        sale.setIdOrCardNumber(idOrCardNumber);
        sale.setLoyaltyCardNumber(loyaltyMember == null ? null : loyaltyMember.getCardNumber());
        sale.setVatableSales(vatableSales);
        sale.setVatAmount(vatAmount);
        sale.setDiscountAmount(discountAmount);
        sale.setPointsEarned(pointsEarned);
        sale.setPointsRedeemed(pointsRedeemed);
        sale.setTotalAmount(finalTotal);
        sale.setCashTendered(cashTendered);
        // Change is the customer's tender minus the final amount payable.
        sale.setChangeAmount(cashTendered.subtract(finalTotal).setScale(2, RoundingMode.HALF_UP));

        for (SaleItem saleItem : saleItems) {
            sale.addItem(saleItem);
        }
        if (loyaltyMember != null) {
            BigDecimal previousPoints = loyaltyMember.getTotalPoints() == null
                    ? ZERO : loyaltyMember.getTotalPoints();
            loyaltyMember.setTotalPoints(
                    previousPoints.subtract(pointsRedeemed).add(pointsEarned)
                            .setScale(2, RoundingMode.HALF_UP));
            loyaltyMemberRepository.save(loyaltyMember);
        }
        // Persist stock, sale, and loyalty points together; alerts run only after commit.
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
                customerType,
                idOrCardNumber,
                vatableSales,
                vatAmount,
                discountAmount,
                pointsEarned,
                pointsRedeemed,
                finalTotal,
                cashTendered,
                sale.getChangeAmount(),
                loyaltyMember == null ? null : loyaltyMember.getFullName(),
                loyaltyMember == null ? null : loyaltyMember.getTotalPoints(),
                receiptItems);
    }

    private String cleanInput(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String normalizeCardNumber(String value) {
        String cleanedValue = cleanInput(value);
        return cleanedValue == null ? null : cleanedValue.toUpperCase(Locale.ROOT);
    }
}
