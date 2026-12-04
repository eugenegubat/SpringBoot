package com.grocerypos.controller;

import com.grocerypos.dto.ProductForm;
import com.grocerypos.model.Product;
import com.grocerypos.service.ProductService;
import com.grocerypos.security.SessionAuthorization;
import jakarta.servlet.http.HttpSession;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class InventoryController {

    private final ProductService productService;
    private final SessionAuthorization authorization;

    public InventoryController(ProductService productService, SessionAuthorization authorization) {
        this.productService = productService;
        this.authorization = authorization;
    }

    @GetMapping("/inventory")
    public String listInventory(
            @RequestParam(value = "editId", required = false) Long editId,
            Model model,
            HttpSession session) {
        authorization.requireAuthenticated(session);
        boolean isAdmin = authorization.isAdmin(session);
        if (!isAdmin) {
            editId = null;
        }
        List<Product> products = productService.getAllProducts();
        List<Product> lowStockProducts = new ArrayList<>();
        long outOfStockCount = 0;
        for (Product product : products) {
            if (product.isLowStock()) {
                lowStockProducts.add(product);
                if (product.isOutOfStock()) {
                    outOfStockCount++;
                }
            }
        }

        model.addAttribute("products", products);
        model.addAttribute("lowStockProducts", lowStockProducts);
        model.addAttribute("outOfStockCount", outOfStockCount);
        model.addAttribute("lowStockCount", lowStockProducts.size() - outOfStockCount);
        model.addAttribute("isAdmin", isAdmin);
        ProductForm productForm = new ProductForm();
        if (editId != null) {
            Product product = productService.getProductById(editId).orElse(null);
            if (product != null) {
                productForm.setId(product.getId());
                productForm.setProductName(product.getName());
                productForm.setCategory(product.getCategory());
                productForm.setPrice(product.getPrice());
                productForm.setStockQuantity(product.getStockQuantity());
                productForm.setReorderLevel(product.getReorderLevel());
                productForm.setCurrentImageUrl(product.getImageUrl());
            } else {
                model.addAttribute("errorMessage", "That product no longer exists.");
                editId = null;
            }
        }
        model.addAttribute("productForm", productForm);
        model.addAttribute("openProductModal", isAdmin && editId != null);
        return "products";
    }
}
