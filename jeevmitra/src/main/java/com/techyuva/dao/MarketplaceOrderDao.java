package com.techyuva.dao;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.FirestoreUserService.ProfileException;
import com.techyuva.config.FirebaseConfig;
import com.techyuva.model.MarketplaceOrder;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Communicates with:
 *   1. The JeevMitra Spring Boot Payment Backend (http://localhost:8081 by default;
 *      override via PAYMENT_BACKEND_URL env var or -Dpayment.backend.url=...)
 *   2. Cloud Firestore REST API collection: orders
 *
 * NEVER stores or reads the Razorpay Secret Key in this desktop client.
 */
public class MarketplaceOrderDao {

    private static final String DEFAULT_BACKEND_URL = "http://localhost:8081";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(25);

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final Gson gson = new Gson();

    public record BackendOrderCreated(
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

    public record BackendVerificationResult(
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

    public static String getBackendBaseUrl() {
        String env = System.getenv("PAYMENT_BACKEND_URL");
        if (env != null && !env.isBlank()) return trimSlash(env.trim());
        String prop = System.getProperty("payment.backend.url");
        if (prop != null && !prop.isBlank()) return trimSlash(prop.trim());
        return DEFAULT_BACKEND_URL;
    }

    public CompletableFuture<BackendOrderCreated> createRazorpayOrder(
            String productId,
            int quantity,
            String userId,
            String customerName,
            String customerEmail,
            String customerPhone,
            String deliveryAddress
    ) {
        JsonObject payload = new JsonObject();
        payload.addProperty("productId", productId);
        payload.addProperty("quantity", quantity);
        payload.addProperty("userId", userId);
        payload.addProperty("customerName", customerName == null ? "" : customerName);
        payload.addProperty("customerEmail", customerEmail == null ? "" : customerEmail);
        payload.addProperty("customerPhone", customerPhone == null ? "" : customerPhone);
        payload.addProperty("deliveryAddress", deliveryAddress);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(getBackendBaseUrl() + "/api/payments/create-order"))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(payload)))
                .build();

        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        JsonObject json = JsonParser.parseString(resp.body()).getAsJsonObject();
                        return new BackendOrderCreated(
                                str(json, "receiptOrderId"),
                                str(json, "razorpayOrderId"),
                                str(json, "razorpayKeyId"),
                                json.get("amountPaise").getAsLong(),
                                json.get("amountInr").getAsInt(),
                                str(json, "currency"),
                                str(json, "productId"),
                                str(json, "productName"),
                                json.get("unitPriceInr").getAsInt(),
                                json.get("quantity").getAsInt(),
                                str(json, "description")
                        );
                    }
                    throw new IllegalStateException(extractBackendError(resp.statusCode(), resp.body(),
                            "Could not create Razorpay order on payment backend."));
                })
                .exceptionally(ex -> { throw translateThrowable(ex, "Payment backend (" + getBackendBaseUrl() + ")"); });
    }

    public CompletableFuture<BackendVerificationResult> verifyRazorpayPayment(
            String razorpayOrderId,
            String razorpayPaymentId,
            String razorpaySignature,
            String userId
    ) {
        JsonObject payload = new JsonObject();
        payload.addProperty("razorpayOrderId", razorpayOrderId);
        payload.addProperty("razorpayPaymentId", razorpayPaymentId);
        payload.addProperty("razorpaySignature", razorpaySignature);
        payload.addProperty("userId", userId);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(getBackendBaseUrl() + "/api/payments/verify"))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(payload)))
                .build();

        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    JsonObject json = FirebaseAuthService.parseJsonObjectSafely(resp.body());
                    if (json != null && json.has("verified")) {
                        return new BackendVerificationResult(
                                json.get("verified").getAsBoolean(),
                                json.has("duplicate") && json.get("duplicate").getAsBoolean(),
                                str(json, "receiptOrderId"),
                                str(json, "razorpayOrderId"),
                                str(json, "razorpayPaymentId"),
                                json.has("totalAmountInr") ? json.get("totalAmountInr").getAsInt() : 0,
                                json.has("amountPaise") ? json.get("amountPaise").getAsLong() : 0L,
                                str(json, "paymentStatus"),
                                str(json, "orderStatus"),
                                str(json, "message")
                        );
                    }
                    throw new IllegalStateException(extractBackendError(resp.statusCode(), resp.body(),
                            "Could not verify Razorpay payment on backend."));
                })
                .exceptionally(ex -> { throw translateThrowable(ex, "Payment backend"); });
    }

    public CompletableFuture<MarketplaceOrder> saveVerifiedOrder(MarketplaceOrder order, String idToken) {
        if (order == null || isBlank(order.getOrderId()) || isBlank(order.getUserId()) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in to save your order."));
        }
        String docName;
        String commitUrl;
        try {
            docName = buildDocumentResourceName(order.getOrderId());
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fields = toFirestoreFields(order);

        JsonObject doc = new JsonObject();
        doc.addProperty("name", docName);
        doc.add("fields", fields);

        JsonObject pre = new JsonObject();
        pre.addProperty("exists", false);

        JsonArray transforms = new JsonArray();
        transforms.add(serverTimestampTransform("createdAt"));
        transforms.add(serverTimestampTransform("orderDateTime"));

        JsonObject write = new JsonObject();
        write.add("update", doc);
        write.add("currentDocument", pre);
        write.add("updateTransforms", transforms);

        JsonArray writes = new JsonArray();
        writes.add(write);
        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(commitUrl))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + idToken)
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                .build();

        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        order.setOrderDateTime(Instant.now().toString());
                        return order;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "saveVerifiedOrder(orders)", resp.statusCode(), resp.body(),
                            "Payment succeeded, but saving the order to Firebase failed. Please contact support with Payment ID: "
                                    + order.getRazorpayPaymentId());
                })
                .exceptionally(ex -> { throw translateThrowable(ex, "Firebase"); });
    }

    public CompletableFuture<List<MarketplaceOrder>> fetchOrdersForUser(String userId, String idToken) {
        if (isBlank(userId) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(new ProfileException("MISSING_AUTH", "Please sign in first."));
        }
        String url;
        try {
            url = buildDocumentsBaseUrl() + ":runQuery";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fromCol = new JsonObject();
        fromCol.addProperty("collectionId", MarketplaceOrder.COLLECTION_ORDERS);
        JsonArray from = new JsonArray();
        from.add(fromCol);

        JsonObject field = new JsonObject();
        field.addProperty("fieldPath", "userId");
        JsonObject val = new JsonObject();
        val.addProperty("stringValue", userId.trim());
        JsonObject ff = new JsonObject();
        ff.add("field", field);
        ff.addProperty("op", "EQUAL");
        ff.add("value", val);
        JsonObject where = new JsonObject();
        where.add("fieldFilter", ff);
        JsonObject sq = new JsonObject();
        sq.add("from", from);
        sq.add("where", where);
        JsonObject body = new JsonObject();
        body.add("structuredQuery", sq);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + idToken)
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                .build();

        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        List<MarketplaceOrder> list = new ArrayList<>();
                        JsonElement el = JsonParser.parseString(resp.body());
                        if (el.isJsonArray()) {
                            for (JsonElement item : el.getAsJsonArray()) {
                                if (item.isJsonObject() && item.getAsJsonObject().has("document")) {
                                    list.add(fromFirestoreDocument(item.getAsJsonObject().getAsJsonObject("document")));
                                }
                            }
                        }
                        return list;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "fetchOrders(orders)", resp.statusCode(), resp.body(),
                            "Could not load orders from Firebase.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex, "Firebase"); });
    }

    public static JsonObject toFirestoreFields(MarketplaceOrder o) {
        JsonObject f = new JsonObject();
        putStr(f, "orderId", o.getOrderId());
        putStr(f, "userId", o.getUserId());
        putStr(f, "customerName", o.getCustomerName());
        putStr(f, "customerEmail", o.getCustomerEmail());
        putStr(f, "productName", o.getProductName());
        putStr(f, "productId", o.getProductId());
        putInt(f, "productPrice", o.getProductPrice());
        putInt(f, "quantity", o.getQuantity());
        putInt(f, "totalAmount", o.getTotalAmount());
        putStr(f, "deliveryAddress", o.getDeliveryAddress());
        putStr(f, "razorpayOrderId", o.getRazorpayOrderId());
        putStr(f, "razorpayPaymentId", o.getRazorpayPaymentId());
        putStr(f, "paymentStatus", o.getPaymentStatus());
        putStr(f, "orderStatus", o.getOrderStatus());
        return f;
    }

    public static MarketplaceOrder fromFirestoreDocument(JsonObject doc) {
        JsonObject f = doc != null && doc.has("fields") && doc.get("fields").isJsonObject()
                ? doc.getAsJsonObject("fields") : new JsonObject();
        return new MarketplaceOrder(
                readStr(f, "orderId"),
                readStr(f, "userId"),
                readStr(f, "customerName"),
                readStr(f, "customerEmail"),
                readStr(f, "productName"),
                readStr(f, "productId"),
                readInt(f, "productPrice"),
                readInt(f, "quantity"),
                readInt(f, "totalAmount"),
                readStr(f, "deliveryAddress"),
                readStr(f, "razorpayOrderId"),
                readStr(f, "razorpayPaymentId"),
                readStr(f, "paymentStatus"),
                readStr(f, "orderStatus"),
                readTs(f, "orderDateTime")
        );
    }

    private static String extractBackendError(int statusCode, String body, String fallback) {
        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(body);
        if (json != null && json.has("error") && json.get("error").isJsonPrimitive()) {
            return json.get("error").getAsString() + " (HTTP " + statusCode + ")";
        }
        return fallback + " (HTTP " + statusCode + ")";
    }

    private RuntimeException translateThrowable(Throwable ex, String service) {
        Throwable cause = ex;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof ProfileException pe) return pe;
        if (cause instanceof IllegalStateException ise) return ise;
        if (cause instanceof IllegalArgumentException iae) return iae;
        if (cause instanceof HttpTimeoutException) {
            return new IllegalStateException(service + " request timed out.", cause);
        }
        if (cause instanceof ConnectException || cause instanceof UnknownHostException
                || cause instanceof UnresolvedAddressException || cause instanceof IOException) {
            return new IllegalStateException("Unable to reach " + service
                    + ". Ensure the Spring Boot payment backend is running on " + getBackendBaseUrl() + ".", cause);
        }
        return new IllegalStateException("Unexpected error communicating with " + service + ".", cause);
    }

    private static JsonObject serverTimestampTransform(String fieldPath) {
        JsonObject tr = new JsonObject();
        tr.addProperty("fieldPath", fieldPath);
        tr.addProperty("setToServerValue", "REQUEST_TIME");
        return tr;
    }

    private static String buildDocumentsBaseUrl() {
        String projectId = FirebaseConfig.getProjectId();
        return FirebaseConfig.FIRESTORE_BASE_URL + projectId.trim()
                + "/databases/" + FirebaseConfig.FIRESTORE_DATABASE_ID + "/documents";
    }

    private static String buildDocumentResourceName(String docId) {
        String projectId = FirebaseConfig.getProjectId();
        return "projects/" + projectId.trim()
                + "/databases/" + FirebaseConfig.FIRESTORE_DATABASE_ID
                + "/documents/" + MarketplaceOrder.COLLECTION_ORDERS + "/" + docId.trim();
    }

    private static void putStr(JsonObject f, String k, String v) {
        JsonObject w = new JsonObject();
        w.addProperty("stringValue", v == null ? "" : v.trim());
        f.add(k, w);
    }

    private static void putInt(JsonObject f, String k, int v) {
        JsonObject w = new JsonObject();
        w.addProperty("integerValue", String.valueOf(v));
        f.add(k, w);
    }

    private static String str(JsonObject obj, String k) {
        return obj != null && obj.has(k) && obj.get(k).isJsonPrimitive() ? obj.get(k).getAsString() : "";
    }

    private static String readStr(JsonObject f, String k) {
        if (f == null || !f.has(k) || !f.get(k).isJsonObject()) return "";
        JsonObject w = f.getAsJsonObject(k);
        return w.has("stringValue") && w.get("stringValue").isJsonPrimitive()
                ? w.get("stringValue").getAsString() : "";
    }

    private static int readInt(JsonObject f, String k) {
        if (f == null || !f.has(k) || !f.get(k).isJsonObject()) return 0;
        JsonObject w = f.getAsJsonObject(k);
        if (w.has("integerValue") && w.get("integerValue").isJsonPrimitive()) {
            try { return Integer.parseInt(w.get("integerValue").getAsString()); }
            catch (NumberFormatException ignored) { return 0; }
        }
        return 0;
    }

    private static String readTs(JsonObject f, String k) {
        if (f == null || !f.has(k) || !f.get(k).isJsonObject()) return "";
        JsonObject w = f.getAsJsonObject(k);
        if (w.has("timestampValue") && w.get("timestampValue").isJsonPrimitive()) {
            return w.get("timestampValue").getAsString();
        }
        return readStr(f, k);
    }

    private static String trimSlash(String s) {
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
