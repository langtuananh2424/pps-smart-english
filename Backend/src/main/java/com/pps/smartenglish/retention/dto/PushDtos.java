package com.pps.smartenglish.retention.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class PushDtos {

    public static final int MAX_ENDPOINT = 1000;

    private PushDtos() {}

    public record Keys(
            @NotBlank(message = "{required}") @Size(max = 200, message = "{text_max}") String p256dh,
            @NotBlank(message = "{required}") @Size(max = 200, message = "{text_max}") String auth) {}

    public record SubscribeRequest(
            @NotBlank(message = "{required}") @Size(max = MAX_ENDPOINT, message = "{text_max}") String endpoint,
            @NotNull(message = "{required}") @Valid Keys keys) {}

    public record UnsubscribeRequest(@NotBlank(message = "{required}") @Size(max = MAX_ENDPOINT, message = "{text_max}") String endpoint) {}

    public record Subscribed(Long id) {}

    /** publicKey null khi chưa cấu hình VAPID. */
    public record VapidKey(String publicKey) {}
}
