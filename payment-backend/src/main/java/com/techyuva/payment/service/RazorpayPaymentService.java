package com.techyuva.payment.service;

import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.techyuva.payment.config.ProductCatalog;
import com.techyuva.payment.config.RazorpayProperties;
import com.techyuva.payment.model.CreateOrderRequest;
import com.techyuva.payment.model.CreateOrderResponse;
import com.techyuva.payment.model.VerifyPaymentRequest;
import com.techyuva.payment.model.VerifyPaymentResponse;
import org.json.JSONObject;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles authoritative server-side Razorpay order creation, HMAC-SHA256 signature verification,
 * server-side amount enforcement, and duplicate payment protection.
 *
 * Security guarantees:
 *   - Client NEVER supplies the charged price or total; server computes price * quantity from ProductCatalog.
 *   - Razorpay Key Secret NEVER leaves this backend service.
 *   - Payment signatures are checked using constant-time HMAC-SHA256 comparison.
 *   - Duplicate payment callbacks are rejected without re-confirming or duplicating orders.
 */
@Service
public class RazorpayPaymentService {

    private static final String ID_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RazorpayProperties properties;
    private final Map<String, PendingOrder> ordersByRazorpayId = new ConcurrentHashMap<>();
    private final Set<String> processedPaymentIds = ConcurrentHashMap.newKeySet();

    public record PendingOrder(
            String receiptOrderId,
            String razorpayOrderId,
            String userId,
            String productId,
            String productName,
            int unitPriceInr,
            int quantity,
            int totalAmountInr,
            long amountPaise,
            String deliveryAddress,
            boolean verified,
            String verifiedPaymentId
    ) {}

    public RazorpayPaymentService(RazorpayProperties properties) {
        this.properties = properties;
    }

    public CreateOrderResponse createOrder(CreateOrderRequest req) {
        properties.requireConfigured();

        ProductCatalog.CatalogProduct product = ProductCatalog.findById(req.productId())
                .orElseThrow(() -> new IllegalArgumentException("Unknown product ID: " + req.productId()));

        if (req.quantity() < 1 || req.quantity() > 99) {
            throw new IllegalArgumentException("Quantity must be between 1 and 99.");
        }
        if (req.deliveryAddress() == null || req.deliveryAddress().isBlank()) {
            throw new IllegalArgumentException("Please enter your full delivery address.");
        }

        // Server-side authoritative amount calculation (INR -> paise).
        int totalInr = Math.multiplyExact(product.priceInr(), req.quantity());
        long amountPaise = Math.multiplyExact((long) totalInr, 100L);
        String receiptOrderId = generateReceiptId();

        try {
            RazorpayClient client = new RazorpayClient(properties.getKeyId(), properties.getKeySecret());
            JSONObject payload = new JSONObject();
            payload.put("amount", amountPaise);
            payload.put("currency", properties.getCurrency());
            payload.put("receipt", receiptOrderId);
            JSONObject notes = new JSONObject();
            notes.put("productId", product.productId());
            notes.put("productName", product.name());
            notes.put("quantity", req.quantity());
            notes.put("userId", req.userId());
            payload.put("notes", notes);

            Order order = client.orders.create(payload);
            String razorpayOrderId = order.get("id");

            ordersByRazorpayId.put(razorpayOrderId, new PendingOrder(
                    receiptOrderId, razorpayOrderId, req.userId().trim(),
                    product.productId(), product.name(), product.priceInr(),
                    req.quantity(), totalInr, amountPaise, req.deliveryAddress().trim(),
                    false, null
            ));

            return new CreateOrderResponse(
                    receiptOrderId,
                    razorpayOrderId,
                    properties.getKeyId(), // Public Key ID only — NEVER secret!
                    amountPaise,
                    totalInr,
                    properties.getCurrency(),
                    product.productId(),
                    product.name(),
                    product.priceInr(),
                    req.quantity(),
                    product.name() + " × " + req.quantity()
            );
        } catch (RazorpayException ex) {
            throw new IllegalStateException("Razorpay order creation failed: " + ex.getMessage(), ex);
        }
    }

    public VerifyPaymentResponse verifyPayment(VerifyPaymentRequest req) {
        properties.requireConfigured();

        PendingOrder order = ordersByRazorpayId.get(req.razorpayOrderId().trim());
        if (order == null) {
            throw new IllegalArgumentException("Order not found or expired: " + req.razorpayOrderId());
        }
        if (!order.userId().equals(req.userId().trim())) {
            throw new SecurityException("Authenticated user does not match the order owner.");
        }

        // Duplicate payment protection (per-order and per-payment ID)
        synchronized (ordersByRazorpayId) {
            PendingOrder latest = ordersByRazorpayId.get(req.razorpayOrderId().trim());
            if (latest.verified() || processedPaymentIds.contains(req.razorpayPaymentId().trim())) {
                return new VerifyPaymentResponse(
                        false, true, latest.receiptOrderId(), latest.razorpayOrderId(),
                        req.razorpayPaymentId().trim(), latest.totalAmountInr(), latest.amountPaise(),
                        "DUPLICATE", "CONFIRMED",
                        "Payment has already been verified and processed. Duplicate order blocked."
                );
            }

            boolean valid = verifyHmacSha256Signature(
                    req.razorpayOrderId().trim(),
                    req.razorpayPaymentId().trim(),
                    req.razorpaySignature().trim(),
                    properties.getKeySecret()
            );

            if (!valid) {
                return new VerifyPaymentResponse(
                        false, false, latest.receiptOrderId(), latest.razorpayOrderId(),
                        req.razorpayPaymentId().trim(), latest.totalAmountInr(), latest.amountPaise(),
                        "FAILED", "PENDING",
                        "Payment signature verification failed. Order was NOT confirmed."
                );
            }

            processedPaymentIds.add(req.razorpayPaymentId().trim());
            ordersByRazorpayId.put(latest.razorpayOrderId(), new PendingOrder(
                    latest.receiptOrderId(), latest.razorpayOrderId(), latest.userId(),
                    latest.productId(), latest.productName(), latest.unitPriceInr(),
                    latest.quantity(), latest.totalAmountInr(), latest.amountPaise(),
                    latest.deliveryAddress(), true, req.razorpayPaymentId().trim()
            ));

            return new VerifyPaymentResponse(
                    true, false, latest.receiptOrderId(), latest.razorpayOrderId(),
                    req.razorpayPaymentId().trim(), latest.totalAmountInr(), latest.amountPaise(),
                    "SUCCESS", "CONFIRMED",
                    "Payment verified successfully."
            );
        }
    }

    /**
     * Constant-time HMAC-SHA256 verification matching Razorpay's official specification:
     * signature = hex(HMAC_SHA256(razorpay_order_id + "|" + razorpay_payment_id, key_secret))
     */
    public static boolean verifyHmacSha256Signature(
            String razorpayOrderId, String razorpayPaymentId, String providedSignature, String keySecret
    ) {
        if (isBlank(razorpayOrderId) || isBlank(razorpayPaymentId)
                || isBlank(providedSignature) || isBlank(keySecret)) {
            return false;
        }
        try {
            String payload = razorpayOrderId + "|" + razorpayPaymentId;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(keySecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expectedBytes = HexFormat.of().formatHex(
                    mac.doFinal(payload.getBytes(StandardCharsets.UTF_8))).toLowerCase()
                    .getBytes(StandardCharsets.UTF_8);
            byte[] actualBytes = providedSignature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8);
            return MessageDigest.isEqual(expectedBytes, actualBytes);
        } catch (Exception ex) {
            return false;
        }
    }

    public static String computeSignatureForTest(String orderId, String paymentId, String secret) {
        try {
            String payload = orderId + "|" + paymentId;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    private static String generateReceiptId() {
        StringBuilder sb = new StringBuilder("JM-ORD-");
        for (int i = 0; i < 6; i++) {
            sb.append(ID_CHARS.charAt(RANDOM.nextInt(ID_CHARS.length())));
        }
        return sb.toString();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
