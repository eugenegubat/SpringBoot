package com.grocerypos;

import com.grocerypos.model.Product;
import com.grocerypos.model.Sale;
import com.grocerypos.model.SaleItem;
import com.grocerypos.model.User;
import com.grocerypos.model.LoyaltyMember;
import com.grocerypos.repository.ProductRepository;
import com.grocerypos.repository.LoyaltyMemberRepository;
import com.grocerypos.repository.SaleItemRepository;
import com.grocerypos.repository.SaleRepository;
import com.grocerypos.repository.UserRepository;
import com.grocerypos.service.UserService;
import com.grocerypos.service.LoyaltyMemberService;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:roles-history;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.bootstrap.admin-username=admin",
        "app.bootstrap.admin-password=admin123",
        "app.bootstrap.cashier-username=cashier",
        "app.bootstrap.cashier-password=cashier123"
})
@AutoConfigureMockMvc
class RoleAndHistoryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private LoyaltyMemberRepository loyaltyMemberRepository;

    @Autowired
    private SaleRepository saleRepository;

    @Autowired
    private SaleItemRepository saleItemRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private LoyaltyMemberService loyaltyMemberService;

    @BeforeEach
    void resetDatabase() {
        saleItemRepository.deleteAll();
        saleRepository.deleteAll();
        loyaltyMemberRepository.deleteAll();
        productRepository.deleteAll();
        userRepository.deleteAll();
        userService.ensureDefaultUsers();
    }

    @Test
    void defaultAccountsHaveRolesAndHashedPasswords() throws Exception {
        User admin = userRepository.findByUsername("admin").orElseThrow();
        User cashier = userRepository.findByUsername("cashier").orElseThrow();

        assertEquals("ADMIN", admin.getRole());
        assertEquals("CASHIER", cashier.getRole());
        assertNotEquals("admin123", admin.getPassword());
        assertNotEquals("cashier123", cashier.getPassword());
        assertTrue(admin.getPassword().startsWith("$2"));
        assertTrue(cashier.getPassword().startsWith("$2"));

        admin.setPassword("admin123");
        userRepository.saveAndFlush(admin);
        assertTrue(userService.authenticate("admin", "admin123").orElseThrow()
                .getPassword().startsWith("$2"));

        mockMvc.perform(post("/login").param("username", "admin").param("password", "admin123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/products"));
        mockMvc.perform(post("/login").param("username", "cashier").param("password", "cashier123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/products"));
    }

    @Test
    void missingLoginFieldsShowLoginErrorInsteadOfErrorPage() throws Exception {
        mockMvc.perform(post("/login"))
                .andExpect(status().isOk())
                .andExpect(view().name("login"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Invalid username or password!")));
    }

    @Test
    void loyaltyMembersAreSeededAndCashiersCanRegisterMembersWithoutManagingStaff() throws Exception {
        loyaltyMemberService.ensureSampleMembers();
        assertEquals(3, loyaltyMemberRepository.count());

        MockHttpSession cashierSession = login("cashier", "cashier123");
        mockMvc.perform(get("/loyalty-members").session(cashierSession))
                .andExpect(status().isOk())
                .andExpect(view().name("members"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Juan Dela Cruz")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Loyalty Members")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Manage Users"))));

        mockMvc.perform(post("/loyalty-members").session(cashierSession)
                        .param("fullName", "New Member")
                        .param("cardNumber", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/loyalty-members"));
        assertEquals("New Member", loyaltyMemberRepository.findByCardNumber("GUD-1004")
                .orElseThrow().getFullName());

        mockMvc.perform(get("/loyalty-members/lookup")
                        .session(cashierSession)
                        .param("cardNumber", "GUD-1004"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("New Member")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("totalPoints")));

        mockMvc.perform(get("/users").session(cashierSession))
                .andExpect(status().isForbidden());

        MockHttpSession adminSession = login("admin", "admin123");
        mockMvc.perform(get("/loyalty-members").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("members"));
    }

    @Test
    void cashierCanRemoveLoyaltyMemberAndMissingMemberIsHandledGracefully() throws Exception {
        var member = loyaltyMemberRepository.saveAndFlush(
                new LoyaltyMember("GUD-1010", "Remove Me"));
        MockHttpSession cashierSession = login("cashier", "cashier123");

        mockMvc.perform(get("/loyalty-members").session(cashierSession))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<th>Actions</th>")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">Remove</button>")));

        mockMvc.perform(post("/loyalty-members/{id}/remove", member.getId()).session(cashierSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/loyalty-members"))
                .andExpect(flash().attribute("successMessage", "Loyalty member removed."));
        assertFalse(loyaltyMemberRepository.existsById(member.getId()));
        mockMvc.perform(get("/loyalty-members/lookup")
                        .session(cashierSession)
                        .param("cardNumber", member.getCardNumber()))
                .andExpect(status().isNotFound())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Loyalty card not found")));

        mockMvc.perform(post("/loyalty-members/{id}/remove", member.getId()).session(cashierSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage", "Loyalty member not found."));
    }

    @Test
    void cashierCanViewInventoryButCannotManageProductsOrUsers() throws Exception {
        Product product = productRepository.saveAndFlush(
                new Product("Coffee", "Drinks", new BigDecimal("3.00"), 2, 4));
        MockHttpSession cashierSession = login("cashier", "cashier123");

        mockMvc.perform(get("/inventory").session(cashierSession))
                .andExpect(status().isOk())
                .andExpect(view().name("products"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Read-only view")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("LOW STOCK")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("3.00")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Cashier Staff")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Cashier : Cashier Staff")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("id=\"addProductButton\""))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("class=\"edit-btn\""))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Manage Users"))));

        mockMvc.perform(post("/products/{id}/restock", product.getId())
                        .session(cashierSession).param("quantity", "5"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/products/delete/{id}", product.getId()).session(cashierSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/products/save").session(cashierSession)
                        .param("productName", "Blocked").param("price", "1.00")
                        .param("stockQuantity", "1").param("reorderLevel", "1"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/users").session(cashierSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/users").session(cashierSession))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanManageUsersAndClearSalesWithoutDeletingProductsOrUsers() throws Exception {
        MockHttpSession adminSession = login("admin", "admin123");
        mockMvc.perform(get("/users").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("users"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Manage Users")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Current account (cannot be deleted)")));

        mockMvc.perform(post("/users").session(adminSession)
                        .param("fullName", "New Staff")
                        .param("username", "newstaff")
                        .param("password", "newpass123")
                        .param("role", "CASHIER"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/users"));
        User created = userRepository.findByUsername("newstaff").orElseThrow();
        assertEquals("CASHIER", created.getRole());
        assertNotEquals("newpass123", created.getPassword());

        mockMvc.perform(post("/users").session(adminSession)
                        .param("fullName", "Duplicate Staff")
                        .param("username", "newstaff")
                        .param("password", "anotherpass")
                        .param("role", "CASHIER"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("already in use")));

        User admin = userRepository.findByUsername("admin").orElseThrow();
        mockMvc.perform(post("/users/{id}/delete", admin.getId()).session(adminSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage",
                        org.hamcrest.Matchers.containsString("currently using")));
        assertThrows(IllegalArgumentException.class, () -> userService.deleteUser(admin.getId(), -1L));

        Product product = productRepository.saveAndFlush(
                new Product("Rice", "Grocery", new BigDecimal("2.50"), 5, 2));
        Sale sale = new Sale();
        sale.setReceiptNumber("history-receipt");
        sale.setCreatedAt(LocalDateTime.of(2026, 12, 3, 12, 30));
        sale.setCashierUsername("cashier");
        sale.setTotalAmount(new BigDecimal("5.00"));
        sale.setCashTendered(new BigDecimal("10.00"));
        sale.setChangeAmount(new BigDecimal("5.00"));
        sale.setPointsEarned(new BigDecimal("1.00"));
        sale.setPointsRedeemed(new BigDecimal("2.00"));
        SaleItem item = new SaleItem();
        item.setProduct(product);
        item.setProductName("Rice");
        item.setUnitPrice(new BigDecimal("2.50"));
        item.setQuantity(2);
        item.setLineTotal(new BigDecimal("5.00"));
        sale.addItem(item);
        saleRepository.saveAndFlush(sale);

        mockMvc.perform(get("/sales").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("sales"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Dec 03, 2026, 12:30 PM")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Rice")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Points Redeemed")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("2.00")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Clear History")));

        MockHttpSession cashierSession = login("cashier", "cashier123");
        mockMvc.perform(post("/sales/clear").session(cashierSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/sales/clear").session(adminSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/sales"));

        assertEquals(0, saleRepository.count());
        assertEquals(0, saleItemRepository.count());
        assertEquals(1, productRepository.count());
        assertEquals(3, userRepository.count());
    }

    @Test
    void salesHistoryShowsPeriodTotalsForTodayWeekMonthAndAllTime() throws Exception {
        LocalDate today = LocalDate.now();
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate priorToWeek = weekStart.minusDays(1);
        boolean priorSaleIsThisMonth = YearMonth.from(priorToWeek).equals(YearMonth.from(today));
        saleRepository.saveAll(List.of(
                createSale("today-receipt", today.atTime(12, 0), "10.00"),
                createSale("prior-week-receipt", priorToWeek.atTime(12, 0), "5.00")));

        MockHttpSession adminSession = login("admin", "admin123");
        mockMvc.perform(get("/sales").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Sales Report / Period Totals")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "id=\"periodTotalSales\">10.00")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "id=\"periodTransactionCount\">1</strong>")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "data-sales-period=\"This Week\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "data-total-sales=\"10.00\" data-transactions=\"1\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "data-sales-period=\"This Month\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "data-total-sales=\"" + (priorSaleIsThisMonth ? "15.00" : "10.00")
                                + "\" data-transactions=\"" + (priorSaleIsThisMonth ? "2" : "1") + "\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "data-sales-period=\"All Time\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "data-total-sales=\"15.00\" data-transactions=\"2\"")));
    }

    private Sale createSale(String receiptNumber, LocalDateTime createdAt, String totalAmount) {
        Sale sale = new Sale();
        sale.setReceiptNumber(receiptNumber);
        sale.setCreatedAt(createdAt);
        sale.setCashierUsername("cashier");
        sale.setTotalAmount(new BigDecimal(totalAmount));
        sale.setCashTendered(new BigDecimal(totalAmount));
        sale.setChangeAmount(BigDecimal.ZERO);
        return sale;
    }

    private MockHttpSession login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/login")
                        .param("username", username)
                        .param("password", password))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
