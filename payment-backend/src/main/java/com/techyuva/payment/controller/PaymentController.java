package com.techyuva.payment.controller;

import com.techyuva.payment.config.RazorpayProperties;
import com.techyuva.payment.model.CreateOrderRequest;
import com.techyuva.payment.model.CreateOrderResponse;
import com.techyuva.payment.model.VerifyPaymentRequest;
import com.techyuva.payment.model.VerifyPaymentResponse;
import com.techyuva.payment.service.RazorpayPaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final RazorpayPaymentService paymentService;
    private final RazorpayProperties properties;

    public PaymentController(RazorpayPaymentService paymentService, RazorpayProperties properties) {
        this.paymentService = paymentService;
        this.properties = properties;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "service", "jeevmitra-payment-backend",
                "status", "UP",
                "razorpayConfigured", properties.isConfigured(),
                "currency", properties.getCurrency()
        );
    }

    @PostMapping("/create-order")
    public ResponseEntity<CreateOrderResponse> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(paymentService.createOrder(request));
    }

    @PostMapping("/verify")
    public ResponseEntity<VerifyPaymentResponse> verify(@Valid @RequestBody VerifyPaymentRequest request) {
        VerifyPaymentResponse response = paymentService.verifyPayment(request);
        if (response.duplicate()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
        }
        if (!response.verified()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
        return ResponseEntity.ok(response);
    }
}
