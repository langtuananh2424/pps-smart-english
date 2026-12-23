package com.pps.smartenglish.commerce.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreateOrderRequest(
        @NotEmpty(message = "{products_empty}") @Size(max = 20, message = "{products_max}")
        List<@NotNull(message = "{item_null}") Long> productIds) {}
