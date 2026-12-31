package com.techyuva.payment.model;

public record CreateOrderResponse(
        String receiptOrderId,
        String razorpayOrderId,
        String razorpayKeyId,
        long amountPaise,
        int amountInr,
        String currency,
        String productId,
        String productName,
        int unitPriceInr,
        int quantity,
        String description
) {}
