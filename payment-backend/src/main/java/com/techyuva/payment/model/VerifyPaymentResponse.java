package com.techyuva.payment.model;

public record VerifyPaymentResponse(
        boolean verified,
        boolean duplicate,
        String receiptOrderId,
        String razorpayOrderId,
        String razorpayPaymentId,
        int totalAmountInr,
        long amountPaise,
        String paymentStatus,
        String orderStatus,
        String message
) {}
