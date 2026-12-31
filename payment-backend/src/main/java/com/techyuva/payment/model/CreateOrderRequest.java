package com.techyuva.payment.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record CreateOrderRequest(
        @NotBlank(message = "productId is required") String productId,
        @Min(value = 1, message = "quantity must be at least 1")
        @Max(value = 99, message = "quantity must not exceed 99") int quantity,
        @NotBlank(message = "userId is required") String userId,
        String customerName,
        String customerEmail,
        String customerPhone,
        @NotBlank(message = "deliveryAddress is required") String deliveryAddress
) {}
