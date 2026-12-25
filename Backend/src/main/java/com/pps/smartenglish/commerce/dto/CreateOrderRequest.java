package com.pps.smartenglish.commerce.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

public record CreateOrderRequest(
        @NotEmpty(message = "{products_empty}") @Size(max = 20, message = "{products_max}")
        List<@NotNull(message = "{item_null}") Long> productIds,
        /* FR-COM-08: productId -> khóa tặng học viên chọn; vắng = không chọn. */
        @Size(max = 20, message = "{products_max}")
        Map<Long, @NotNull(message = "{item_null}") @Size(max = 50, message = "{bonus_choice_too_many}")
                List<@NotNull(message = "{item_null}") Long>> bonusChoices) {}
