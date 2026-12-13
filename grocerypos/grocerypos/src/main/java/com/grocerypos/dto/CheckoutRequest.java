package com.grocerypos.dto;

import com.grocerypos.model.CustomerType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;

public record CheckoutRequest(
        @NotEmpty List<@Valid ItemRequest> items,
        @NotNull @DecimalMin("0.00") BigDecimal cashTendered,
        CustomerType customerType,
        String idNumber,
        String loyaltyCardNumber,
        @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal pointsRedeemed) {

    public CheckoutRequest(List<ItemRequest> items, BigDecimal cashTendered) {
        this(items, cashTendered, CustomerType.REGULAR, null, null, BigDecimal.ZERO);
    }

    public CheckoutRequest(
            List<ItemRequest> items,
            BigDecimal cashTendered,
            CustomerType customerType,
            String idNumber,
            String loyaltyCardNumber) {
        this(items, cashTendered, customerType, idNumber, loyaltyCardNumber, BigDecimal.ZERO);
    }

    public record ItemRequest(
            @NotNull @Positive Long productId,
            @NotNull @Positive Integer quantity) {
    }
}
