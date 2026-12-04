package com.grocerypos;

import com.grocerypos.dto.CheckoutRequest;
import com.grocerypos.model.Product;
import com.grocerypos.repository.ProductRepository;
import com.grocerypos.repository.SaleItemRepository;
import com.grocerypos.repository.SaleRepository;
import com.grocerypos.service.CheckoutService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:checkout;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class CheckoutServiceIntegrationTest {

    @Autowired
    private CheckoutService checkoutService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private SaleRepository saleRepository;

    @Autowired
    private SaleItemRepository saleItemRepository;

    @BeforeEach
    void cleanDatabase() {
        saleItemRepository.deleteAll();
        saleRepository.deleteAll();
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
