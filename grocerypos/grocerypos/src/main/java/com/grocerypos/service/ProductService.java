package com.grocerypos.service;

import com.grocerypos.model.Product;
import com.grocerypos.observer.StockChangeNotifier;
import com.grocerypos.repository.ProductRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final StockChangeNotifier stockChangeNotifier;

    public ProductService(ProductRepository productRepository, StockChangeNotifier stockChangeNotifier) {
        this.productRepository = productRepository;
        this.stockChangeNotifier = stockChangeNotifier;
    }

    public List<Product> getAllProducts() {
        return productRepository.findAll();
    }

    public Optional<Product> getProductById(Long id) {
        return productRepository.findById(id);
    }

    public List<Product> searchProducts(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return getAllProducts();
        }
        String searchTerm = keyword.trim();
        List<Product> results = new ArrayList<>(
                productRepository.findByNameContainingIgnoreCaseOrCategoryContainingIgnoreCase(
                        searchTerm, searchTerm));
        try {
            productRepository.findById(Long.parseLong(searchTerm)).ifPresent(product -> {
                boolean alreadyIncluded = results.stream()
                        .anyMatch(result -> result.getId().equals(product.getId()));
                if (!alreadyIncluded) {
                    results.add(product);
                }
            });
        } catch (NumberFormatException ignored) {
            // Non-numeric search terms can still match product names or categories.
        }
        return results;
    }

    public Product saveProduct(Product product) {
        if (product == null) {
            throw new IllegalArgumentException("Product details are required.");
        }
        BigDecimal price = product.getPrice();
        if (price == null || price.signum() < 0) {
            throw new IllegalArgumentException("Price must be zero or greater.");
        }
        if (product.getStockQuantity() == null || product.getStockQuantity() < 0) {
            throw new IllegalArgumentException("Stock quantity must be zero or greater.");
        }
        if (product.getReorderLevel() == null || product.getReorderLevel() < 0) {
            throw new IllegalArgumentException("Reorder level must be zero or greater.");
        }
        int previousStock = product.getStockQuantity();
        if (product.getId() != null) {
            previousStock = productRepository.findById(product.getId())
                    .map(existing -> existing.getStockQuantity() == null ? 0 : existing.getStockQuantity())
                    .orElse(previousStock);
        }
        Product savedProduct = productRepository.save(product);
        stockChangeNotifier.notifyStockChanged(savedProduct, previousStock, "inventory-save");
        return savedProduct;
    }

    public void deleteProduct(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Product no longer exists."));
        productRepository.delete(product);
    }

    @Transactional
    public Product restockProduct(Long id, Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new IllegalArgumentException("Restock quantity must be greater than zero.");
        }
        Product product = productRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Product no longer exists."));
        if (product.getStockQuantity() == null) {
            throw new IllegalArgumentException("Product stock is not available for restocking.");
        }
        int previousStock = product.getStockQuantity();
        try {
            product.setStockQuantity(Math.addExact(previousStock, quantity));
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("The resulting stock quantity is too large.");
        }
        Product savedProduct = productRepository.save(product);
        stockChangeNotifier.notifyStockChanged(savedProduct, previousStock, "inventory-restock");
        return savedProduct;
    }
}