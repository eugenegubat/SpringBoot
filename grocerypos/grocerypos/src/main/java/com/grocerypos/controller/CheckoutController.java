package com.grocerypos.controller;

import com.grocerypos.dto.CheckoutRequest;
import com.grocerypos.dto.ReceiptResponse;
import com.grocerypos.service.CheckoutService;
import com.grocerypos.security.SessionAuthorization;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/checkout")
public class CheckoutController {

    private final CheckoutService checkoutService;
    private final SessionAuthorization authorization;

    public CheckoutController(CheckoutService checkoutService, SessionAuthorization authorization) {
        this.checkoutService = checkoutService;
        this.authorization = authorization;
    }

    @PostMapping
    public ResponseEntity<ReceiptResponse> checkout(
            @Valid @RequestBody CheckoutRequest request,
            HttpSession session) {
        String cashierUsername = authorization.requireAuthenticated(session).getUsername();
        return ResponseEntity.ok(checkoutService.checkout(request, cashierUsername));
    }

    @ExceptionHandler({
            IllegalArgumentException.class,
            MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class
    })
    public ResponseEntity<Map<String, String>> handleCheckoutError(Exception exception) {
        String message;
        if (exception instanceof IllegalArgumentException) {
            message = exception.getMessage();
        } else if (exception instanceof MethodArgumentNotValidException validationException) {
            message = validationException.getBindingResult().getFieldErrors().stream()
                    .findFirst()
                    .map(error -> error.getDefaultMessage())
                    .orElse("Invalid checkout request.");
        } else {
            message = "Checkout request body is invalid.";
        }
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }
}
