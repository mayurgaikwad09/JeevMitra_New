package com.techyuva.payment.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Loads Razorpay API credentials strictly from environment variables or untracked razorpay.properties.
 * Never logs or exposes the Key Secret to any client response.
 */
@Component
public class RazorpayProperties {

    private final String keyId;
    private final String keySecret;
    private final String currency;

    public RazorpayProperties(
            @Value("${razorpay.key.id:}") String keyId,
            @Value("${razorpay.key.secret:}") String keySecret,
            @Value("${razorpay.currency:INR}") String currency
    ) {
        this.keyId = clean(keyId);
        this.keySecret = clean(keySecret);
        this.currency = isBlank(currency) ? "INR" : currency.trim().toUpperCase();
    }

    public String getKeyId() { return keyId; }
    public String getKeySecret() { return keySecret; }
    public String getCurrency() { return currency; }

    public boolean isConfigured() {
        return !isBlank(keyId)
                && !isBlank(keySecret)
                && !keyId.contains("YOUR_KEY_ID")
                && !keySecret.contains("YOUR_RAZORPAY_KEY_SECRET");
    }

    public void requireConfigured() {
        if (!isConfigured()) {
            throw new IllegalStateException(
                    "Razorpay Test Mode credentials are not configured on the backend. "
                            + "Set RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET environment variables "
                            + "or create untracked payment-backend/razorpay.properties.");
        }
    }

    private static String clean(String v) {
        if (v == null) return "";
        String s = v.trim();
        if (s.length() >= 2 && ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'")))) {
            s = s.substring(1, s.length() - 1).trim();
        }
        return s;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
