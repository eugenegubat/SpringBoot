package com.grocerypos;

import com.grocerypos.service.ProductImageStorageService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductImageStorageServiceTest {

    private static final Pattern LOWERCASE_HYPHENATED_FILENAME =
            Pattern.compile("fresh-apples-[0-9a-f-]+\\.png");

    @TempDir
    Path temporaryDirectory;

    @Test
    void storesImageWithSanitizedProductNameAndPublicUrl() throws Exception {
        MockMultipartFile image = new MockMultipartFile(
                "image", "apple.png", "image/png", validPng());
        ProductImageStorageService storage = new ProductImageStorageService(temporaryDirectory.toString());

        String imageUrl = storage.store(image, "Fresh Apples!");

        String filename = imageUrl.substring("/images/products/".length());
        assertTrue(LOWERCASE_HYPHENATED_FILENAME.matcher(filename).matches());
        assertEquals("/images/products/" + filename, imageUrl);
        assertTrue(Files.exists(temporaryDirectory.resolve(filename)));
    }

    @Test
    void rejectsFilesThatDoNotMatchTheirImageExtension() {
        MockMultipartFile image = new MockMultipartFile(
                "image", "not-an-image.png", "image/png", "not an image".getBytes());
        ProductImageStorageService storage = new ProductImageStorageService(temporaryDirectory.toString());

        assertThrows(IllegalArgumentException.class, () -> storage.store(image, "Product"));
    }

    private byte[] validPng() throws Exception {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}
