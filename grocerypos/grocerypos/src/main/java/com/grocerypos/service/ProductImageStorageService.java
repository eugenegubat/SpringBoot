package com.grocerypos.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ProductImageStorageService {

    private final Path imageDirectory;

    public ProductImageStorageService(
            @Value("${app.product-images.directory:src/main/resources/static/images/products}") String imageDirectory) {
        this.imageDirectory = Path.of(imageDirectory).toAbsolutePath().normalize();
    }

    public String store(MultipartFile image, String productName) throws IOException {
        if (image == null || image.isEmpty()) {
            return null;
        }

        String extension = getExtension(image.getOriginalFilename());
        byte[] content = image.getBytes();
        if (!hasImageSignature(content, extension)) {
            throw new IllegalArgumentException("Upload a valid PNG, JPEG, GIF, or WEBP image.");
        }

        String slug = Normalizer.normalize(productName, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (slug.isEmpty()) {
            slug = "product";
        }

        String filename = slug + "-" + UUID.randomUUID() + extension;
        Files.createDirectories(imageDirectory);
        Files.write(imageDirectory.resolve(filename), content);
        return "/images/products/" + filename;
    }

    private String getExtension(String originalFilename) {
        if (originalFilename == null) {
            throw new IllegalArgumentException("The uploaded image must have a supported file extension.");
        }
        int separator = Math.max(originalFilename.lastIndexOf('/'), originalFilename.lastIndexOf('\\'));
        int dot = originalFilename.lastIndexOf('.');
        if (dot <= separator) {
            throw new IllegalArgumentException("The uploaded image must have a supported file extension.");
        }

        String extension = originalFilename.substring(dot).toLowerCase(Locale.ROOT);
        if (!extension.equals(".png") && !extension.equals(".jpg") && !extension.equals(".jpeg")
                && !extension.equals(".gif") && !extension.equals(".webp")) {
            throw new IllegalArgumentException("Upload a PNG, JPEG, GIF, or WEBP image.");
        }
        return extension;
    }

    private boolean hasImageSignature(byte[] content, String extension) throws IOException {
        if (extension.equals(".png")) {
            byte[] signature = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
            return startsWith(content, signature) && isDecodableImage(content);
        }
        if (extension.equals(".jpg") || extension.equals(".jpeg")) {
            return content.length >= 3 && (content[0] & 0xFF) == 0xFF
                    && (content[1] & 0xFF) == 0xD8 && (content[2] & 0xFF) == 0xFF
                    && isDecodableImage(content);
        }
        if (extension.equals(".gif")) {
            return startsWith(content, new byte[] {'G', 'I', 'F', '8'})
                    && content.length >= 6 && (content[4] == '7' || content[4] == '9') && content[5] == 'a'
                    && isDecodableImage(content);
        }
        return content.length >= 12 && startsWith(content, new byte[] {'R', 'I', 'F', 'F'})
                && content[8] == 'W' && content[9] == 'E' && content[10] == 'B' && content[11] == 'P';
    }

    private boolean isDecodableImage(byte[] content) throws IOException {
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(content));
        return decoded != null;
    }

    private boolean startsWith(byte[] content, byte[] signature) {
        if (content.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if (content[i] != signature[i]) {
                return false;
            }
        }
        return true;
    }
}
