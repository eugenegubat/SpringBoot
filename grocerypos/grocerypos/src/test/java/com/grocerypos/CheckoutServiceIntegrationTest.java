package com.grocerypos;

import com.grocerypos.dto.CheckoutRequest;
import com.grocerypos.model.CustomerType;
import com.grocerypos.model.LoyaltyMember;
import com.grocerypos.model.Product;
import com.grocerypos.repository.ProductRepository;
import com.grocerypos.repository.LoyaltyMemberRepository;
import com.grocerypos.repository.SaleItemRepository;
import com.grocerypos.repository.SaleRepository;
import com.grocerypos.service.CheckoutService;
import com.grocerypos.service.LoyaltyMemberService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:checkout;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.bootstrap.admin-username=admin",
        "app.bootstrap.admin-password=admin123",
        "app.bootstrap.cashier-username=cashier",
        "app.bootstrap.cashier-password=cashier123"
})
class CheckoutServiceIntegrationTest {

    @Autowired
    private CheckoutService checkoutService;

    @Autowired
    private LoyaltyMemberService loyaltyMemberService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private LoyaltyMemberRepository loyaltyMemberRepository;

    @Autowired
    private SaleRepository saleRepository;

    @Autowired
    private SaleItemRepository saleItemRepository;

    @BeforeEach
    void cleanDatabase() {
        saleItemRepository.deleteAll();
        saleRepository.deleteAll();
        loyaltyMemberRepository.deleteAll();
        productRepository.deleteAll();
    }

    @Test
    void checkoutPersistsSaleAndDeductsStock() {
        Product product = productRepository.saveAndFlush(
                new Product("Rice", "Grocery", new BigDecimal("2.50"), 10, 2));
        CheckoutRequest request = new CheckoutRequest(
                List.of(new CheckoutRequest.ItemRequest(product.getId(), 2)),
                new BigDecimal("10.00"));

        var receipt = checkoutService.checkout(request, "cashier1");

        assertEquals(new BigDecimal("5.00"), receipt.totalAmount());
        assertEquals(new BigDecimal("5.00"), receipt.changeAmount());
        assertEquals("cashier1", receipt.cashierUsername());
        assertEquals(8, productRepository.findById(product.getId()).orElseThrow().getStockQuantity());
        assertEquals(1, saleRepository.count());
        assertEquals(1, saleItemRepository.count());
        assertEquals("Rice", saleItemRepository.findAll().get(0).getProductName());
    }

    @Test
    void regularLoyaltyCheckoutBreaksDownVatAndAwardsPoints() {
        Product product = productRepository.saveAndFlush(
                new Product("Basket", "Grocery", new BigDecimal("112.00"), 10, 2));
        loyaltyMemberRepository.saveAndFlush(new LoyaltyMember("SMAC-123", "Test Member"));
        CheckoutRequest request = new CheckoutRequest(
                List.of(new CheckoutRequest.ItemRequest(product.getId(), 1)),
                new BigDecimal("112.00"),
                CustomerType.REGULAR,
                null,
                "SMAC-123");

        var receipt = checkoutService.checkout(request, "cashier1");
        var sale = saleRepository.findAll().get(0);

        assertEquals(new BigDecimal("100.00"), sale.getVatableSales());
        assertEquals(new BigDecimal("12.00"), sale.getVatAmount());
        assertEquals(new BigDecimal("0.00"), sale.getDiscountAmount());
        assertEquals(new BigDecimal("1.12"), sale.getPointsEarned());
        assertEquals("SMAC-123", sale.getIdOrCardNumber());
        assertEquals(new BigDecimal("112.00"), receipt.totalAmount());
    }

    @Test
    void seniorPwdCheckoutRemovesVatBeforeDiscountAndDoesNotAwardLoyaltyPoints() {
        Product product = productRepository.saveAndFlush(
                new Product("Basket", "Grocery", new BigDecimal("112.00"), 10, 2));
        CheckoutRequest request = new CheckoutRequest(
                List.of(new CheckoutRequest.ItemRequest(product.getId(), 1)),
                new BigDecimal("80.00"),
                CustomerType.SENIOR_PWD,
                "PWD-456",
                "SMAC-123");

        var receipt = checkoutService.checkout(request, "cashier1");
        var sale = saleRepository.findAll().get(0);

        assertEquals(new BigDecimal("100.00"), sale.getVatableSales());
        assertEquals(new BigDecimal("0.00"), sale.getVatAmount());
        assertEquals(new BigDecimal("20.00"), sale.getDiscountAmount());
        assertEquals(new BigDecimal("0.00"), sale.getPointsEarned());
        assertEquals("PWD-456", sale.getIdOrCardNumber());
        assertEquals(new BigDecimal("80.00"), receipt.totalAmount());
        assertEquals(new BigDecimal("0.00"), receipt.changeAmount());
    }

    @Test
    void seniorPwdCheckoutRequiresAnIdNumber() {
        Product product = productRepository.saveAndFlush(
                new Product("Basket", "Grocery", new BigDecimal("112.00"), 10, 2));
        CheckoutRequest request = new CheckoutRequest(
                List.of(new CheckoutRequest.ItemRequest(product.getId(), 1)),
                new BigDecimal("100.00"),
                CustomerType.SENIOR_PWD,
                " ",
                null);

        assertThrows(IllegalArgumentException.class, () -> checkoutService.checkout(request, "cashier1"));

        assertEquals(10, productRepository.findById(product.getId()).orElseThrow().getStockQuantity());
        assertEquals(0, saleRepository.count());
    }

    @Test
    void registeredLoyaltyCardAccumulatesPointsAndIsRecordedOnSale() {
        Product product = productRepository.saveAndFlush(
                new Product("Basket", "Grocery", new BigDecimal("112.00"), 10, 2));
        var member = loyaltyMemberRepository.saveAndFlush(
                new LoyaltyMember("GUD-1001", "Juan Dela Cruz"));
        CheckoutRequest request = new CheckoutRequest(
                List.of(new CheckoutRequest.ItemRequest(product.getId(), 1)),
                new BigDecimal("112.00"),
                CustomerType.REGULAR,
                null,
                member.getCardNumber());

        checkoutService.checkout(request, "cashier1");
        var receipt = checkoutService.checkout(request, "cashier1");
        var savedSale = saleRepository.findAll().get(0);

        assertEquals(new BigDecimal("2.24"), loyaltyMemberRepository.findById(member.getId())
                .orElseThrow().getTotalPoints());
        assertEquals("GUD-1001", savedSale.getLoyaltyCardNumber());
        assertEquals(new BigDecimal("1.12"), savedSale.getPointsEarned());
        assertEquals("Juan Dela Cruz", receipt.loyaltyMemberName());
        assertEquals(new BigDecimal("2.24"), receipt.loyaltyMemberTotalPoints());
    }

    @Test
    void unknownRegularLoyaltyCardRejectsCheckoutWithoutChangingStock() {
        Product product = productRepository.saveAndFlush(
                new Product("Basket", "Grocery", new BigDecimal("112.00"), 10, 2));
        CheckoutRequest request = new CheckoutRequest(
                List.of(new CheckoutRequest.ItemRequest(product.getId(), 1)),
                new BigDecimal("112.00"),
                CustomerType.REGULAR,
                null,
                "GUD-9999");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> checkoutService.checkout(request, "cashier1"));

        assertEquals("Loyalty card not found. Please register the member first in Loyalty Members.",
                exception.getMessage());
        assertEquals(10, productRepository.findById(product.getId()).orElseThrow().getStockQuantity());
        assertEquals(0, saleRepository.count());
    }

    @Test
    void removedLoyaltyCardCannotBeUsedForCheckout() {
        Product product = productRepository.saveAndFlush(
                new Product("Basket", "Grocery", new BigDecimal("112.00"), 10, 2));
        LoyaltyMember member = loyaltyMemberRepository.saveAndFlush(
                new LoyaltyMember("GUD-1011", "Removed Member"));
        assertTrue(loyaltyMemberService.removeMember(member.getId()));

        CheckoutRequest request = new CheckoutRequest(
                List.of(new CheckoutRequest.ItemRequest(product.getId(), 1)),
                new BigDecimal("112.00"),
                CustomerType.REGULAR,
                null,
                member.getCardNumber());

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> checkoutService.checkout(request, "cashier1"));

        assertEquals("Loyalty card not found. Please register the member first in Loyalty Members.",
                exception.getMessage());
        assertEquals(10, productRepository.findById(product.getId()).orElseThrow().getStockQuantity());
        assertEquals(0, saleRepository.count());
    }

    @Test
    void redeemedPointsReduceTotalAndMemberBalanceWithoutEarningNewPoints() {
        Product product = productRepository.saveAndFlush(
                new Product("Basket", "Grocery", new BigDecimal("112.00"), 10, 2));
        LoyaltyMember member = new LoyaltyMember("GUD-2001", "Redeeming Member");
        member.setTotalPoints(new BigDecimal("10.00"));
        member = loyaltyMemberRepository.saveAndFlush(member);
        CheckoutRequest request = new CheckoutRequest(
                List.of(new CheckoutRequest.ItemRequest(product.getId(), 1)),
                new BigDecimal("107.00"),
                CustomerType.REGULAR,
                null,
                member.getCardNumber(),
                new BigDecimal("5.00"));

        var receipt = checkoutService.checkout(request, "cashier1");
        var sale = saleRepository.findAll().get(0);

        assertEquals(new BigDecimal("107.00"), receipt.totalAmount());
        assertEquals(new BigDecimal("0.00"), receipt.changeAmount());
        assertEquals(new BigDecimal("0.00"), receipt.pointsEarned());
        assertEquals(new BigDecimal("5.00"), receipt.pointsRedeemed());
        assertEquals(new BigDecimal("5.00"), loyaltyMemberRepository.findById(member.getId())
                .orElseThrow().getTotalPoints());
        assertEquals(new BigDecimal("5.00"), sale.getPointsRedeemed());
        assertEquals(new BigDecimal("0.00"), sale.getPointsEarned());
    }

    @Test
    void checkoutRejectsNegativeExcessiveAndIneligiblePointRedemption() {
        Product product = productRepository.saveAndFlush(
                new Product("Basket", "Grocery", new BigDecimal("112.00"), 10, 2));
        LoyaltyMember member = new LoyaltyMember("GUD-2002", "Test Member");
        member.setTotalPoints(new BigDecimal("200.00"));
        loyaltyMemberRepository.saveAndFlush(member);
        List<CheckoutRequest.ItemRequest> items =
                List.of(new CheckoutRequest.ItemRequest(product.getId(), 1));

        assertThrows(IllegalArgumentException.class, () -> checkoutService.checkout(
                new CheckoutRequest(items, new BigDecimal("112.00"), CustomerType.REGULAR,
                        null, member.getCardNumber(), new BigDecimal("-0.01")),
                "cashier1"));
        assertThrows(IllegalArgumentException.class, () -> checkoutService.checkout(
                new CheckoutRequest(items, new BigDecimal("112.00"), CustomerType.REGULAR,
                        null, member.getCardNumber(), new BigDecimal("0.001")),
                "cashier1"));
        assertThrows(IllegalArgumentException.class, () -> checkoutService.checkout(
                new CheckoutRequest(items, new BigDecimal("112.00"), CustomerType.REGULAR,
                        null, member.getCardNumber(), new BigDecimal("200.01")),
                "cashier1"));
        assertThrows(IllegalArgumentException.class, () -> checkoutService.checkout(
                new CheckoutRequest(items, new BigDecimal("112.00"), CustomerType.REGULAR,
                        null, member.getCardNumber(), new BigDecimal("112.01")),
                "cashier1"));
        assertThrows(IllegalArgumentException.class, () -> checkoutService.checkout(
                new CheckoutRequest(items, new BigDecimal("112.00"), CustomerType.REGULAR,
                        null, null, new BigDecimal("1.00")),
                "cashier1"));
        assertThrows(IllegalArgumentException.class, () -> checkoutService.checkout(
                new CheckoutRequest(items, new BigDecimal("80.00"), CustomerType.SENIOR_PWD,
                        "PWD-789", member.getCardNumber(), new BigDecimal("1.00")),
                "cashier1"));

        assertEquals(10, productRepository.findById(product.getId()).orElseThrow().getStockQuantity());
        assertEquals(new BigDecimal("200.00"), loyaltyMemberRepository.findById(member.getId())
                .orElseThrow().getTotalPoints());
        assertEquals(0, saleRepository.count());
    }

    @Test
    void insufficientCashDoesNotPersistSaleOrDeductStock() {
        Product product = productRepository.saveAndFlush(
                new Product("Milk", "Dairy", new BigDecimal("3.00"), 5, 1));
        CheckoutRequest request = new CheckoutRequest(
                List.of(new CheckoutRequest.ItemRequest(product.getId(), 2)),
                new BigDecimal("5.00"));

        assertThrows(IllegalArgumentException.class, () -> checkoutService.checkout(request, "cashier1"));

        assertEquals(5, productRepository.findById(product.getId()).orElseThrow().getStockQuantity());
        assertEquals(0, saleRepository.count());
    }

    @Test
    void insufficientStockDoesNotPersistSaleOrDeductStock() {
        Product product = productRepository.saveAndFlush(
                new Product("Eggs", "Dairy", new BigDecimal("1.00"), 1, 1));
        CheckoutRequest request = new CheckoutRequest(
                List.of(new CheckoutRequest.ItemRequest(product.getId(), 2)),
                new BigDecimal("10.00"));

        assertThrows(IllegalArgumentException.class, () -> checkoutService.checkout(request, "cashier1"));

        assertEquals(1, productRepository.findById(product.getId()).orElseThrow().getStockQuantity());
        assertEquals(0, saleRepository.count());
    }
}
