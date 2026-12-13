package com.grocerypos;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import com.grocerypos.model.Product;
import com.grocerypos.model.Sale;
import com.grocerypos.model.SaleItem;
import com.grocerypos.repository.ProductRepository;
import com.grocerypos.repository.SaleItemRepository;
import com.grocerypos.repository.SaleRepository;
import com.grocerypos.service.ProductService;
import com.grocerypos.service.UserService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockHttpSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.bootstrap.admin-username=admin",
        "app.bootstrap.admin-password=admin123",
        "app.bootstrap.cashier-username=cashier",
        "app.bootstrap.cashier-password=cashier123",
        "app.product-images.directory=target/test-product-images"
})
@AutoConfigureMockMvc
class ProductServiceIntegrationTest {

    @Autowired
    private ProductService productService;

    @Autowired
    private UserService userService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private SaleRepository saleRepository;

    @Autowired
    private SaleItemRepository saleItemRepository;

    @Autowired
    private MockMvc mockMvc;

    private MockHttpSession adminSession;

    @BeforeEach
    void cleanDatabase() {
        saleItemRepository.deleteAll();
        saleRepository.deleteAll();
        productRepository.deleteAll();
        userService.ensureDefaultUsers();
        adminSession = new MockHttpSession();
        adminSession.setAttribute("loggedInUser", "admin");
    }

    @Test
    void restockAddsQuantityToExistingStock() {
        Product product = productRepository.saveAndFlush(
                new Product("Coffee", "Drinks", new BigDecimal("4.25"), 3, 2));

        productService.restockProduct(product.getId(), 7);

        assertEquals(10, productRepository.findById(product.getId()).orElseThrow().getStockQuantity());
    }

    @Test
    void negativeProductPriceAndStockShowFormErrorsWithoutSaving() throws Exception {
        mockMvc.perform(post("/products/save").session(adminSession)
                        .param("productName", "Invalid Price")
                        .param("price", "-1.00")
                        .param("stockQuantity", "1")
                        .param("reorderLevel", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("products"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Please correct the highlighted fields and try again.")));

        mockMvc.perform(post("/products/save").session(adminSession)
                        .param("productName", "Invalid Stock")
                        .param("price", "1.00")
                        .param("stockQuantity", "-1")
                        .param("reorderLevel", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("products"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Stock cannot be negative.")));

        mockMvc.perform(post("/products/save").session(adminSession)
                        .param("productName", "Malformed Price")
                        .param("price", "not-a-number")
                        .param("stockQuantity", "1")
                        .param("reorderLevel", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("products"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Please correct the highlighted fields and try again.")));

        mockMvc.perform(post("/products/save").session(adminSession)
                        .param("productName", "Malformed Stock")
                        .param("price", "1.00")
                        .param("stockQuantity", "not-a-number")
                        .param("reorderLevel", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("products"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Please correct the highlighted fields and try again.")));

        assertEquals(0, productRepository.count());
    }

    @Test
    void malformedRestockQuantityShowsFriendlyMessage() throws Exception {
        Product product = productRepository.saveAndFlush(
                new Product("Coffee", "Drinks", new BigDecimal("4.25"), 3, 2));

        mockMvc.perform(post("/products/{id}/restock", product.getId())
                        .session(adminSession).param("quantity", "invalid"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inventory"))
                .andExpect(flash().attribute("errorMessage",
                        "Enter a valid whole-number restock quantity."));
    }

    @Test
    void soldProductCannotBeDeleted() throws Exception {
        Product product = productRepository.saveAndFlush(
                new Product("Bread", "Bakery", new BigDecimal("1.00"), 2, 1));
        Sale sale = new Sale();
        sale.setReceiptNumber("inventory-receipt");
        sale.setCreatedAt(LocalDateTime.now());
        sale.setCashierUsername("cashier");
        sale.setTotalAmount(new BigDecimal("1.00"));
        sale.setCashTendered(new BigDecimal("1.00"));
        sale.setChangeAmount(new BigDecimal("0.00"));
        SaleItem saleItem = new SaleItem();
        saleItem.setProduct(product);
        saleItem.setProductName(product.getName());
        saleItem.setUnitPrice(product.getPrice());
        saleItem.setQuantity(1);
        saleItem.setLineTotal(product.getPrice());
        sale.addItem(saleItem);
        saleRepository.saveAndFlush(sale);

        assertThrows(DataIntegrityViolationException.class,
                () -> productService.deleteProduct(product.getId()));
        mockMvc.perform(post("/products/delete/{id}", product.getId()).session(adminSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inventory"))
                .andExpect(flash().attribute("errorMessage",
                        org.hamcrest.Matchers.containsString("saved sales")));
        assertEquals(1, productRepository.count());
    }

    @Test
    void inventoryAndPosPagesRenderAndProductCanBeCreatedFromForm() throws Exception {
        mockMvc.perform(get("/inventory").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("products"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Add Product")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Product name")));
        mockMvc.perform(get("/products").param("keyword", "coffee").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("pos"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Current Order")));

        byte[] imageBytes = validPng();
        mockMvc.perform(multipart("/products/save").session(adminSession)
                        .file(new MockMultipartFile("image", "item.png", "image/png", imageBytes))
                        .param("productName", "Inventory Form Item")
                        .param("category", "Test")
                        .param("price", "0.00")
                        .param("stockQuantity", "4")
                        .param("reorderLevel", "1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inventory"));

        Product saved = productRepository.findByNameContainingIgnoreCaseOrCategoryContainingIgnoreCase(
                "Inventory Form Item", "").get(0);
        assertTrue(productService.searchProducts("Test").stream()
                .anyMatch(product -> product.getId().equals(saved.getId())));
        assertTrue(productService.searchProducts(saved.getId().toString()).stream()
                .anyMatch(product -> product.getId().equals(saved.getId())));
        assertEquals(new BigDecimal("0.00"), saved.getPrice());
        assertEquals(4, saved.getStockQuantity());
        assertTrue(saved.getImageUrl().matches("/images/products/inventory-form-item-[0-9a-f-]+\\.png"));
        mockMvc.perform(get(saved.getImageUrl()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(imageBytes));

        mockMvc.perform(multipart("/products/save").session(adminSession)
                        .param("id", saved.getId().toString())
                        .param("productName", "Inventory Form Item")
                        .param("category", "Test")
                        .param("price", "1.25")
                        .param("stockQuantity", "4")
                        .param("reorderLevel", "1"))
                .andExpect(status().is3xxRedirection());
        assertEquals(saved.getImageUrl(),
                productRepository.findById(saved.getId()).orElseThrow().getImageUrl());
    }

    @Test
    void inventoryShowsOutOfStockAndLowStockAlerts() throws Exception {
        productRepository.saveAll(java.util.List.of(
                new Product("Out of Stock Product", "Test",
                        new BigDecimal("1.00"), 0, 5),
                new Product("Low Stock Product", "Test",
                        new BigDecimal("1.00"), 2, 5),
                new Product("Healthy Product", "Test",
                        new BigDecimal("1.00"), 8, 5)));

        mockMvc.perform(get("/inventory").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("1</strong> out of stock")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("1</strong> low stock")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Out of Stock Product")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Low Stock Product")));
    }

    private byte[] validPng() throws Exception {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}
