package com.grocerypos.config;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class ProductImageWebConfig implements WebMvcConfigurer {

    private final String imageDirectory;

    public ProductImageWebConfig(
            @Value("${app.product-images.directory:src/main/resources/static/images/products}") String imageDirectory) {
        String location = Path.of(imageDirectory).toAbsolutePath().normalize().toUri().toString();
        this.imageDirectory = location.endsWith("/") ? location : location + "/";
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/images/products/**")
                .addResourceLocations(imageDirectory, "classpath:/static/images/products/");
    }
}
