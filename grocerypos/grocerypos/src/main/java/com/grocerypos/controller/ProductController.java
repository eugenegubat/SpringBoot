package com.grocerypos.controller;

import com.grocerypos.dto.ProductForm;
import com.grocerypos.model.Product;
import com.grocerypos.service.ProductImageStorageService;
import com.grocerypos.service.ProductService;
import com.grocerypos.security.SessionAuthorization;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/products")
public class ProductController {

    private final ProductService productService;
    private final ProductImageStorageService imageStorageService;
    private final SessionAuthorization authorization;

    public ProductController(
            ProductService productService,
            ProductImageStorageService imageStorageService,
            SessionAuthorization authorization) {
        this.productService = productService;
        this.imageStorageService = imageStorageService;
        this.authorization = authorization;
    }

    @GetMapping
    public String listProducts(
            @RequestParam(value = "keyword", required = false) String keyword,
            Model model,
            HttpSession session) {
        authorization.requireAuthenticated(session);
        model.addAttribute("products", productService.searchProducts(keyword));
        model.addAttribute("keyword", keyword);
        var categories = new ArrayList<String>();
        for (Product product : productService.getAllProducts()) {
            String category = product.getCategory();
            if (category != null && !category.isBlank() && !categories.contains(category)) {
                categories.add(category);
            }
        }
        Collections.sort(categories);
        model.addAttribute("categories", categories);
        return "pos";
    }

    @PostMapping("/save")
    public String saveProduct(
            @Valid @ModelAttribute("productForm") ProductForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes,
            HttpSession session) {
        authorization.requireAdmin(session);
        if (result.hasErrors()) {
            model.addAttribute("errorMessage", "Please correct the highlighted fields and try again.");
            return showInventoryWithForm(model, form);
        }

        Product product;
        if (form.getId() == null) {
            product = new Product();
        } else {
            product = productService.getProductById(form.getId()).orElse(null);
            if (product == null) {
                model.addAttribute("errorMessage", "That product no longer exists.");
                return showInventoryWithForm(model, form);
            }
        }

        String imageUrl = product.getImageUrl();
        if (form.getImage() != null && !form.getImage().isEmpty()) {
            try {
                imageUrl = imageStorageService.store(form.getImage(), form.getProductName());
            } catch (IllegalArgumentException exception) {
                model.addAttribute("errorMessage", exception.getMessage());
                return showInventoryWithForm(model, form);
            } catch (IOException exception) {
                model.addAttribute("errorMessage",
                        "The product image could not be saved. Check the image folder permissions and try again.");
                return showInventoryWithForm(model, form);
            }
        }

        product.setName(form.getProductName().trim());
        product.setCategory(form.getCategory() == null || form.getCategory().isBlank()
                ? null : form.getCategory().trim());
        product.setPrice(form.getPrice());
        product.setStockQuantity(form.getStockQuantity());
        product.setReorderLevel(form.getReorderLevel());
        product.setImageUrl(imageUrl);

        try {
            productService.saveProduct(product);
        } catch (IllegalArgumentException exception) {
            model.addAttribute("errorMessage", exception.getMessage());
            return showInventoryWithForm(model, form);
        } catch (DataIntegrityViolationException exception) {
            model.addAttribute("errorMessage",
                    "Could not save product. Check the entered values and try again.");
            return showInventoryWithForm(model, form);
        }

        redirectAttributes.addFlashAttribute("successMessage",
                form.getId() == null ? "Product added successfully." : "Product updated successfully.");
        return "redirect:/inventory";
    }

    @PostMapping("/{id}/restock")
    public String restockProduct(
            @PathVariable Long id,
            @RequestParam(value = "quantity", required = false) String quantityValue,
            RedirectAttributes redirectAttributes,
            HttpSession session) {
        authorization.requireAdmin(session);
        try {
            int quantity = Integer.parseInt(quantityValue);
            Product product = productService.restockProduct(id, quantity);
            redirectAttributes.addFlashAttribute(
                    "successMessage", product.getName() + " restocked successfully.");
        } catch (NumberFormatException exception) {
            redirectAttributes.addFlashAttribute("errorMessage", "Enter a valid whole-number restock quantity.");
        } catch (IllegalArgumentException exception) {
            redirectAttributes.addFlashAttribute("errorMessage", exception.getMessage());
        }
        return "redirect:/inventory";
    }

    @PostMapping("/delete/{id}")
    public String deleteProduct(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes,
            HttpSession session) {
        authorization.requireAdmin(session);
        try {
            productService.deleteProduct(id);
            redirectAttributes.addFlashAttribute("successMessage", "Product deleted successfully.");
        } catch (DataIntegrityViolationException exception) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "This product is part of saved sales and cannot be deleted.");
        } catch (IllegalArgumentException exception) {
            redirectAttributes.addFlashAttribute("errorMessage", exception.getMessage());
        }
        return "redirect:/inventory";
    }

    private String showInventoryWithForm(Model model, ProductForm form) {
        var products = productService.getAllProducts();
        var lowStockProducts = new ArrayList<Product>();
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
        model.addAttribute("isAdmin", true);
        model.addAttribute("productForm", form);
        model.addAttribute("openProductModal", true);
        return "products";
    }
}
