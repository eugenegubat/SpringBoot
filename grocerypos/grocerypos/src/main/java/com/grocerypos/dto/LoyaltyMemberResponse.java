package com.grocerypos.dto;

import java.math.BigDecimal;

public record LoyaltyMemberResponse(
        String cardNumber,
        String fullName,
        BigDecimal totalPoints) {
}
