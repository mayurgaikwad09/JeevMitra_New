package com.techyuva.controller;

import com.techyuva.Services.SessionManager;
import com.techyuva.dao.MarketplaceOrderDao;
import com.techyuva.dao.MarketplaceOrderDao.BackendOrderCreated;
import com.techyuva.dao.MarketplaceOrderDao.BackendVerificationResult;
import com.techyuva.model.MarketplaceOrder;
import com.techyuva.model.UserProfile;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Coordinates the JeevMitra Marketplace Razorpay payment flow:
 *   1. Validate delivery address, quantity, and authenticated session
 *   2. Create authoritative Razorpay order via Spring Boot backend
 *   3. Verify Razorpay payment signature via Spring Boot backend (never client-side!)
 *   4. Guard against duplicate callbacks / duplicate orders
 *   5. Persist verified order to Firestore collection: orders
 */
public class MarketplacePaymentController {

    private final MarketplaceOrderDao dao;
    private final AtomicBoolean checkoutInFlight = new AtomicBoolean(false);
    private final Set<String> processedPaymentsLocal = ConcurrentHashMap.newKeySet();

    public MarketplacePaymentController() {
        this(new MarketplaceOrderDao());
    }

    public MarketplacePaymentController(MarketplaceOrderDao dao) {
        this.dao = dao != null ? dao : new MarketplaceOrderDao();
    }

    public static String validateOrderInput(String deliveryAddress, int quantity) {
        if (deliveryAddress == null || deliveryAddress.isBlank()) {
            return "Please enter your full delivery address.";
        }
        if (quantity < 1 || quantity > 99) {
            return "Please enter a valid quantity between 1 and 99.";
        }
        return null;
    }

    public static int calculateTotalInr(int unitPriceInr, int quantity) {
        return Math.multiplyExact(unitPriceInr, quantity);
    }

    public static long toPaise(int amountInr) {
        return Math.multiplyExact((long) amountInr, 100L);
    }

    public boolean tryBeginCheckout() {
        return checkoutInFlight.compareAndSet(false, true);
    }

    public void endCheckout() {
        checkoutInFlight.set(false);
    }

    public CompletableFuture<BackendOrderCreated> initiateOrder(
            String productId, int quantity, String deliveryAddress
    ) {
        String err = validateOrderInput(deliveryAddress, quantity);
        if (err != null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(err));
        }
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getCurrentUser()) || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to place an order."));
        }
        UserProfile p = s.getCurrentProfile();
        String name = p != null && !isBlank(p.getDisplayName()) ? p.getDisplayName() : "JeevMitra User";
        String email = p != null && p.getEmail() != null ? p.getEmail() : "";
        String phone = p != null && p.getMobileNumber() != null ? p.getMobileNumber() : "";

        return dao.createRazorpayOrder(productId, quantity, s.getCurrentUser().trim(),
                name, email, phone, deliveryAddress.trim());
    }

    public CompletableFuture<MarketplaceOrder> verifyAndSaveOrder(
            BackendOrderCreated created,
            String deliveryAddress,
            String razorpayOrderId,
            String razorpayPaymentId,
            String razorpaySignature
    ) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getCurrentUser()) || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Session expired. Please sign in again."));
        }
        if (isBlank(razorpayPaymentId) || isBlank(razorpaySignature) || isBlank(razorpayOrderId)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Incomplete Razorpay payment response. Order was NOT confirmed."));
        }
        if (!processedPaymentsLocal.add(razorpayPaymentId.trim())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Duplicate payment callback ignored for payment ID: " + razorpayPaymentId));
        }

        String uid = s.getCurrentUser().trim();
        String token = s.getIdToken();
        UserProfile p = s.getCurrentProfile();
        String name = p != null && !isBlank(p.getDisplayName()) ? p.getDisplayName() : "JeevMitra User";
        String email = p != null && p.getEmail() != null ? p.getEmail() : "";

        return dao.verifyRazorpayPayment(razorpayOrderId, razorpayPaymentId, razorpaySignature, uid)
                .thenCompose(verify -> {
                    if (verify.duplicate()) {
                        return CompletableFuture.failedFuture(
                                new IllegalStateException(verify.message()));
                    }
                    if (!verify.verified()) {
                        processedPaymentsLocal.remove(razorpayPaymentId.trim());
                        return CompletableFuture.failedFuture(
                                new IllegalStateException(verify.message()));
                    }
                    MarketplaceOrder order = new MarketplaceOrder(
                            created.receiptOrderId(),
                            uid,
                            name,
                            email,
                            created.productName(),
                            created.productId(),
                            created.unitPriceInr(),
                            created.quantity(),
                            verify.totalAmountInr(),
                            deliveryAddress.trim(),
                            verify.razorpayOrderId(),
                            verify.razorpayPaymentId(),
                            MarketplaceOrder.PAYMENT_STATUS_SUCCESS,
                            MarketplaceOrder.ORDER_STATUS_CONFIRMED,
                            ""
                    );
                    return dao.saveVerifiedOrder(order, token);
                });
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
