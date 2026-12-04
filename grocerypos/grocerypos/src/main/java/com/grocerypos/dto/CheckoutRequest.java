package com.grocerypos.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;

public record CheckoutRequest(
        @NotEmpty List<@Valid ItemRequest> items,
        @NotNull @DecimalMin("0.00") BigDecimal cashTendered) {

    public record ItemRequest(
            @NotNull @Positive Long productId,
            @NotNull @Positive Integer quantity) {
    }
}
