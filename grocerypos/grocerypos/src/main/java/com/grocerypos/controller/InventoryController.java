package com.grocerypos.controller;

import com.grocerypos.service.ProductService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class InventoryController {

    private final ProductService productService;

    public InventoryController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/inventory")
    public String listInventory(Model model) {
        model.addAttribute("products", productService.getAllProducts());
        return "products";
    }
}
