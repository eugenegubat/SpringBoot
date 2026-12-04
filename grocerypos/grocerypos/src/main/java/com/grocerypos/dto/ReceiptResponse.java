package com.grocerypos.dto;

import java.math.BigDecimal;
import java.util.List;

public record ReceiptResponse(
        String receiptNumber,
        String createdAt,
        String cashierUsername,
        BigDecimal totalAmount,
        BigDecimal cashTendered,
        BigDecimal changeAmount,
        List<ReceiptItemResponse> items) {
}
