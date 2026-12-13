package com.grocerypos;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:application;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.bootstrap.admin-username=admin",
        "app.bootstrap.admin-password=admin123",
        "app.bootstrap.cashier-username=cashier",
        "app.bootstrap.cashier-password=cashier123"
})
class GroceryposApplicationTests {

	@Test
	void contextLoads() {
	}

}
