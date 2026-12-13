package com.grocerypos.dto;

import com.grocerypos.model.CustomerType;
import java.math.BigDecimal;
import java.util.List;

public record ReceiptResponse(
        String receiptNumber,
        String createdAt,
        String cashierUsername,
        CustomerType customerType,
        String idOrCardNumber,
        BigDecimal vatableSales,
        BigDecimal vatAmount,
        BigDecimal discountAmount,
        BigDecimal pointsEarned,
        BigDecimal pointsRedeemed,
        BigDecimal totalAmount,
        BigDecimal cashTendered,
        BigDecimal changeAmount,
        String loyaltyMemberName,
        BigDecimal loyaltyMemberTotalPoints,
        List<ReceiptItemResponse> items) {
}
