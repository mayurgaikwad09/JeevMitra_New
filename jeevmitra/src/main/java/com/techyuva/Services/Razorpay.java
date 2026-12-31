package com.techyuva.Services;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.techyuva.dao.MarketplaceOrderDao;
import com.techyuva.model.MarketplaceOrder;
import com.techyuva.model.UserProfile;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.awt.Desktop;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Razorpay Payment Links integration for JeevMitra Marketplace.
 *
 * Uses com.google.gson (already on project classpath) so it runs directly in VS
 * Code
 * without requiring extra external JARs. Never prints or logs the Razorpay
 * Secret Key.
 *
 * NOTE: For production deployment, supply RAZORPAY_KEY_ID and
 * RAZORPAY_KEY_SECRET
 * via environment variables or a secure backend server rather than client
 * source code.
 */
public class Razorpay {

    private static final String DEFAULT_KEY_ID = "rzp_test_UHoIPLnRyElG1N";
    private static final String DEFAULT_KEY_SECRET = "j0mblWQ1XXbfZVT4Y8DWst7x";

    private static final String GREEN = "#087653";
    private static final String DARK = "#073D30";
    private static final String BG = "#F2FAF6";
    private static final String BORDER = "#DDECE4";

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private static final Gson GSON = new Gson();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final MarketplaceOrderDao orderDao = new MarketplaceOrderDao();
    private final AtomicBoolean paidHandled = new AtomicBoolean(false);
    private ScheduledExecutorService poller;
    private ScheduledFuture<?> pollTask;
    private String activePaymentLinkId;
    private String activePaymentUrl;

    /** Backward-compatible standalone view allowing manual amount entry. */
    public Parent getView() {
        return buildView(null, "JeevMitra Payment", 0, 1, "", 0, false, null);
    }

    /** Opens the payment view pre-filled with the given amount (INR). */
    public Parent getView(double amount) {
        return buildView(null, "JeevMitra Marketplace Order", (int) Math.round(amount), 1, "", amount, true, null);
    }

    /**
     * Full Marketplace checkout view launched from MarketplacePage "Place Order".
     * Sends the calculated order amount to Razorpay Payment Links API, opens
     * checkout
     * in the browser, verifies payment status via GET /v1/payment_links/{id}, and
     * persists the verified order to Firestore collection "orders".
     */
    public Parent getView(
            String productId,
            String productName,
            int unitPriceInr,
            int quantity,
            String deliveryAddress,
            Runnable onBackToMarketplace) {
        double totalAmount = (double) Math.max(0, unitPriceInr) * Math.max(1, quantity);
        return buildView(productId, productName, unitPriceInr, quantity, deliveryAddress,
                totalAmount, true, onBackToMarketplace);
    }

    private Parent buildView(
            String productId,
            String productName,
            int unitPriceInr,
            int quantity,
            String deliveryAddress,
            double prefilledAmount,
            boolean lockedAmount,
            Runnable onBackToMarketplace) {
        stopPolling();
        paidHandled.set(false);
        activePaymentLinkId = null;
        activePaymentUrl = null;

        Button backBtn = new Button("← Back to Marketplace");
        backBtn.setStyle("-fx-background-color:white;-fx-text-fill:" + GREEN
                + ";-fx-font-weight:bold;-fx-border-color:" + BORDER
                + ";-fx-border-radius:8px;-fx-background-radius:8px;-fx-cursor:hand;-fx-padding:8px 14px;");
        backBtn.setOnAction(e -> {
            stopPolling();
            if (onBackToMarketplace != null)
                onBackToMarketplace.run();
        });
        backBtn.setVisible(onBackToMarketplace != null);
        backBtn.setManaged(onBackToMarketplace != null);

        Label titleLabel = new Label("💳  Razorpay Payment");
        titleLabel.setStyle("-fx-font-size:26px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");

        Label subtitleLabel = new Label("Complete your JeevMitra Marketplace payment securely via Razorpay.");
        subtitleLabel.setStyle("-fx-font-size:13px;-fx-text-fill:#42675A;");

        // Order summary card (shown when opened from Marketplace)
        VBox summaryCard = new VBox(6);
        summaryCard.setPadding(new Insets(14));
        summaryCard.setMaxWidth(440);
        summaryCard.setStyle("-fx-background-color:#E4F5EB;-fx-border-color:#B7DEC8;"
                + "-fx-border-radius:10px;-fx-background-radius:10px;");
        if (lockedAmount && productName != null && !productName.isBlank()) {
            Label pLbl = new Label("Product: " + productName + (quantity > 1 ? "  × " + quantity : ""));
            pLbl.setStyle("-fx-font-size:13.5px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");
            Label unitLbl = new Label("Unit Price: ₹" + String.format("%,d", unitPriceInr)
                    + "   |   Total: ₹" + String.format("%,.2f", prefilledAmount));
            unitLbl.setStyle("-fx-font-size:12.5px;-fx-text-fill:#21483A;");
            summaryCard.getChildren().addAll(pLbl, unitLbl);
            if (deliveryAddress != null && !deliveryAddress.isBlank()) {
                Label addrLbl = new Label("Delivery Address: " + deliveryAddress.trim());
                addrLbl.setWrapText(true);
                addrLbl.setStyle("-fx-font-size:12px;-fx-text-fill:#42675A;");
                summaryCard.getChildren().add(addrLbl);
            }
        } else {
            summaryCard.setVisible(false);
            summaryCard.setManaged(false);
        }

        Label amountLabel = new Label(lockedAmount ? "Payable Amount (INR)" : "Enter Amount (INR)");
        amountLabel.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");

        TextField amountField = new TextField();
        amountField.setPromptText("Enter amount in INR");
        amountField.setMaxWidth(440);
        amountField.setStyle("-fx-padding:12px;-fx-font-size:18px;-fx-font-weight:bold;"
                + "-fx-text-fill:" + DARK + ";-fx-background-color:white;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:8px;-fx-background-radius:8px;");
        if (prefilledAmount > 0) {
            amountField.setText(prefilledAmount == Math.rint(prefilledAmount)
                    ? String.valueOf((long) prefilledAmount)
                    : String.format("%.2f", prefilledAmount));
            amountField.setEditable(!lockedAmount);
        }

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(22, 22);
        spinner.setMaxSize(22, 22);
        spinner.setVisible(false);
        spinner.setManaged(false);

        Label statusLabel = new Label("Click 'Pay Now' to open Razorpay Checkout in your browser.");
        statusLabel.setWrapText(true);
        statusLabel.setMaxWidth(400);
        statusLabel.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#42675A;");

        HBox statusRow = new HBox(10, spinner, statusLabel);
        statusRow.setAlignment(Pos.CENTER);

        Button payButton = new Button("💳  Pay Now");
        payButton.setMaxWidth(440);
        payButton.setStyle("-fx-background-color:" + GREEN + ";-fx-text-fill:white;"
                + "-fx-font-size:15.5px;-fx-font-weight:bold;-fx-padding:13px 28px;"
                + "-fx-background-radius:9px;-fx-cursor:hand;");

        Button reopenLinkBtn = new Button("Open Payment Page Again");
        reopenLinkBtn.setVisible(false);
        reopenLinkBtn.setManaged(false);
        reopenLinkBtn.setStyle("-fx-background-color:#2563EB;-fx-text-fill:white;"
                + "-fx-font-weight:bold;-fx-padding:9px 16px;-fx-background-radius:8px;-fx-cursor:hand;");
        reopenLinkBtn.setOnAction(e -> {
            if (activePaymentUrl != null && !activePaymentUrl.isBlank()) {
                openBrowser(activePaymentUrl);
            }
        });

        Button verifyBtn = new Button("✓ Check Payment Status");
        verifyBtn.setVisible(false);
        verifyBtn.setManaged(false);
        verifyBtn.setStyle("-fx-background-color:white;-fx-text-fill:" + GREEN
                + ";-fx-font-weight:bold;-fx-border-color:" + GREEN
                + ";-fx-border-radius:8px;-fx-background-radius:8px;-fx-padding:9px 16px;-fx-cursor:hand;");

        HBox followUpActions = new HBox(10, reopenLinkBtn, verifyBtn);
        followUpActions.setAlignment(Pos.CENTER);

        Runnable checkPaymentNow = () -> {
            if (activePaymentLinkId == null || paidHandled.get())
                return;
            verifyBtn.setDisable(true);
            fetchPaymentLinkStatus(activePaymentLinkId).whenComplete((linkResp, err) -> Platform.runLater(() -> {
                verifyBtn.setDisable(false);
                if (err != null) {
                    statusLabel.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#B91C1C;");
                    statusLabel.setText("Status check error: " + safeMsg(err));
                    return;
                }
                String st = linkResp.status();
                if ("paid".equalsIgnoreCase(st)) {
                    if (!paidHandled.compareAndSet(false, true))
                        return;
                    stopPolling();
                    spinner.setVisible(false);
                    spinner.setManaged(false);
                    payButton.setDisable(true);
                    reopenLinkBtn.setVisible(false);
                    reopenLinkBtn.setManaged(false);
                    verifyBtn.setVisible(false);
                    verifyBtn.setManaged(false);

                    double finalAmt = parseAmountSafe(amountField.getText(), prefilledAmount);
                    int totalInr = (int) Math.round(finalAmt);
                    String orderId = generateOrderId();
                    String rzpOrderRef = activePaymentLinkId;
                    String rzpPayId = (linkResp.paymentId() != null && !linkResp.paymentId().isBlank())
                            ? linkResp.paymentId()
                            : activePaymentLinkId;

                    statusLabel.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:#15803D;");
                    statusLabel.setText("✔ Payment verified! Saving order " + orderId + "...");

                    saveOrderToFirestoreIfSignedIn(
                            orderId, productId, productName, unitPriceInr > 0 ? unitPriceInr : totalInr,
                            Math.max(1, quantity), totalInr, deliveryAddress, rzpOrderRef, rzpPayId)
                            .whenComplete((savedMsg, saveErr) -> Platform.runLater(() -> {
                                if (saveErr != null) {
                                    statusLabel.setStyle(
                                            "-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#92400E;");
                                    statusLabel.setText(
                                            "✔ Payment succeeded (" + rzpPayId + "), but order save had an issue: "
                                                    + safeMsg(saveErr));
                                    showAlert(Alert.AlertType.WARNING, "Payment Received — Save Warning",
                                            "Your Razorpay payment was verified!\n"
                                                    + "Payment ID: " + rzpPayId
                                                    + "\nAmount: ₹" + String.format("%,d", totalInr)
                                                    + "\n\nNote: Could not save to Firestore:\n" + safeMsg(saveErr));
                                } else {
                                    statusLabel
                                            .setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:#15803D;");
                                    statusLabel.setText("✔ Payment Successful & Order Confirmed! (" + orderId + ")");
                                    showAlert(Alert.AlertType.INFORMATION, "Order Placed & Payment Successful!",
                                            "Order ID: " + orderId
                                                    + "\nProduct: "
                                                    + (productName == null ? "Marketplace Order" : productName)
                                                    + " × " + Math.max(1, quantity)
                                                    + "\nTotal Amount: ₹" + String.format("%,d", totalInr)
                                                    + "\nPayment ID: " + rzpPayId
                                                    + "\nPayment Link ID: " + rzpOrderRef
                                                    + "\nStatus: " + savedMsg);
                                }
                            }));
                } else if ("cancelled".equalsIgnoreCase(st) || "expired".equalsIgnoreCase(st)) {
                    stopPolling();
                    spinner.setVisible(false);
                    spinner.setManaged(false);
                    payButton.setDisable(false);
                    statusLabel.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#B91C1C;");
                    statusLabel.setText("Payment " + st + ". You can retry by clicking 'Pay Now'.");
                } else {
                    statusLabel.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#1D4ED8;");
                    statusLabel.setText("Waiting for payment completion in browser... (Current status: " + st + ")");
                }
            }));
        };

        verifyBtn.setOnAction(e -> checkPaymentNow.run());

        payButton.setOnAction(event -> {
            double amount;
            try {
                String amountText = amountField.getText();
                if (amountText == null || amountText.trim().isEmpty()) {
                    showError("Please enter amount.");
                    return;
                }
                amount = Double.parseDouble(amountText.trim());
                if (amount <= 0) {
                    showError("Please enter a valid amount greater than ₹0.");
                    return;
                }
            } catch (NumberFormatException e) {
                showError("Amount must be a valid number.");
                return;
            }

            payButton.setDisable(true);
            spinner.setVisible(true);
            spinner.setManaged(true);
            statusLabel.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:" + GREEN + ";");
            statusLabel.setText("Creating secure Razorpay payment link...");

            String desc = "JeevMitra Marketplace: "
                    + (productName == null || productName.isBlank() ? "Order Payment" : productName)
                    + (quantity > 1 ? " x" + quantity : "");

            CompletableFuture.supplyAsync(() -> {
                try {
                    return createPaymentLinkDetails(amount, desc, productId, quantity);
                } catch (Exception ex) {
                    throw new RuntimeException(ex.getMessage(), ex);
                }
            }).whenComplete((created, err) -> Platform.runLater(() -> {
                if (err != null) {
                    spinner.setVisible(false);
                    spinner.setManaged(false);
                    payButton.setDisable(false);
                    String msg = safeMsg(err);
                    statusLabel.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#B91C1C;");
                    if (isTestModeLimitError(msg)) {
                        statusLabel.setText("Razorpay Test Mode limit reached. You can switch to Demo Payment Mode.");
                        boolean runDemo = promptDemoFallbackDialog(msg);
                        if (runDemo) {
                            completeSimulatedDemoPayment(
                                    amountField, prefilledAmount, productId, productName,
                                    unitPriceInr, quantity, deliveryAddress,
                                    payButton, reopenLinkBtn, verifyBtn, spinner, statusLabel);
                        }
                    } else {
                        statusLabel.setText("Unable to start payment: " + msg);
                        showError("Unable to start Razorpay payment:\n" + msg);
                    }
                    return;
                }

                activePaymentLinkId = created.id();
                activePaymentUrl = created.shortUrl();
                reopenLinkBtn.setVisible(true);
                reopenLinkBtn.setManaged(true);
                verifyBtn.setVisible(true);
                verifyBtn.setManaged(true);
                statusLabel.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#1D4ED8;");
                statusLabel.setText("Razorpay Checkout opened in browser. Waiting for payment confirmation...");

                openBrowser(activePaymentUrl);
                startPolling(checkPaymentNow);
            }));
        });

        HBox topBar = new HBox(backBtn, new Region());
        HBox.setHgrow(topBar.getChildren().get(1), Priority.ALWAYS);
        topBar.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(
                16,
                titleLabel,
                subtitleLabel,
                summaryCard,
                amountLabel,
                amountField,
                payButton,
                statusRow,
                followUpActions);
        card.setAlignment(Pos.CENTER);
        card.setPadding(new Insets(30));
        card.setMaxWidth(520);
        card.setStyle("-fx-background-color:white;-fx-background-radius:16px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:16px;");

        VBox root = new VBox(20, topBar, card);
        root.setAlignment(Pos.TOP_CENTER);
        root.setPadding(new Insets(28, 36, 36, 36));
        root.setStyle("-fx-background-color:" + BG + ";");

        root.sceneProperty().addListener((obs, oldS, newS) -> {
            if (oldS != null && newS == null) {
                stopPolling();
            }
        });
        return root;
    }

    /** Public helper returning just the payment short_url (backward compatible). */
    public String createPaymentLink(double amount) throws Exception {
        return createPaymentLinkDetails(amount, "JeevMitra Marketplace Payment", "", 1).shortUrl();
    }

    /** Calls Razorpay POST /v1/payment_links and returns {id, shortUrl}. */
    public PaymentLinkCreated createPaymentLinkDetails(
            double amount, String description, String productId, int quantity) throws Exception {
        long amountInPaise = Math.round(amount * 100);

        JsonObject requestBody = new JsonObject();
        requestBody.addProperty("amount", amountInPaise);
        requestBody.addProperty("currency", "INR");
        requestBody.addProperty("description",
                description == null || description.isBlank() ? "JeevMitra Marketplace Payment" : description);

        UserProfile profile = SessionManager.getInstance().getCurrentProfile();
        if (profile != null) {
            JsonObject customer = new JsonObject();
            if (profile.getDisplayName() != null && !profile.getDisplayName().isBlank()) {
                customer.addProperty("name", profile.getDisplayName().trim());
            }
            if (profile.getEmail() != null && !profile.getEmail().isBlank()) {
                customer.addProperty("email", profile.getEmail().trim());
            }
            if (profile.getMobileNumber() != null && !profile.getMobileNumber().isBlank()) {
                customer.addProperty("contact", profile.getMobileNumber().trim());
            }
            if (customer.size() > 0) {
                requestBody.add("customer", customer);
            }
        }

        JsonObject notes = new JsonObject();
        notes.addProperty("app", "JeevMitra");
        if (productId != null && !productId.isBlank())
            notes.addProperty("productId", productId);
        notes.addProperty("quantity", String.valueOf(Math.max(1, quantity)));
        if (SessionManager.getInstance().isAuthenticated()) {
            notes.addProperty("userId", SessionManager.getInstance().getCurrentUser());
        }
        requestBody.add("notes", notes);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.razorpay.com/v1/payment_links"))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", buildBasicAuthHeader())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(requestBody)))
                .build();

        HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            System.err.println("[Razorpay] Create payment link failed | HTTP " + response.statusCode());
            throw new RuntimeException(extractRazorpayError(response.statusCode(), response.body()));
        }

        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        String id = json.has("id") ? json.get("id").getAsString() : "";
        String shortUrl = json.has("short_url") ? json.get("short_url").getAsString() : "";
        if (shortUrl.isBlank()) {
            throw new RuntimeException("Razorpay did not return a payment link URL.");
        }
        System.out.println("[Razorpay] Payment link created | id=" + id + " | amountPaise=" + amountInPaise);
        return new PaymentLinkCreated(id, shortUrl);
    }

    /**
     * Polls Razorpay GET /v1/payment_links/{id} to verify actual payment status.
     */
    public CompletableFuture<PaymentLinkStatus> fetchPaymentLinkStatus(String paymentLinkId) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.razorpay.com/v1/payment_links/" + paymentLinkId))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", buildBasicAuthHeader())
                .GET()
                .build();

        return HTTP_CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                        throw new RuntimeException(extractRazorpayError(resp.statusCode(), resp.body()));
                    }
                    JsonObject json = JsonParser.parseString(resp.body()).getAsJsonObject();
                    String status = json.has("status") && json.get("status").isJsonPrimitive()
                            ? json.get("status").getAsString()
                            : "created";
                    String paymentId = "";
                    if (json.has("payments") && json.get("payments").isJsonArray()) {
                        JsonArray arr = json.getAsJsonArray("payments");
                        for (JsonElement el : arr) {
                            if (el.isJsonObject() && el.getAsJsonObject().has("payment_id")) {
                                paymentId = el.getAsJsonObject().get("payment_id").getAsString();
                                break;
                            }
                        }
                    }
                    return new PaymentLinkStatus(status, paymentId);
                });
    }

    private CompletableFuture<String> saveOrderToFirestoreIfSignedIn(
            String orderId, String productId, String productName,
            int unitPriceInr, int quantity, int totalInr, String deliveryAddress,
            String rzpOrderRef, String rzpPayId) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || s.getIdToken() == null || s.getIdToken().isBlank()) {
            return CompletableFuture.completedFuture("PAID (Sign in to save order history in Firebase)");
        }
        UserProfile p = s.getCurrentProfile();
        String custName = p != null && p.getDisplayName() != null ? p.getDisplayName() : s.getDisplayName();
        String custEmail = p != null && p.getEmail() != null ? p.getEmail() : s.getEmail();

        MarketplaceOrder order = new MarketplaceOrder(
                orderId,
                s.getCurrentUser(),
                custName,
                custEmail,
                productName == null ? "Marketplace Order" : productName,
                productId == null ? "" : productId,
                unitPriceInr,
                quantity,
                totalInr,
                deliveryAddress == null ? "" : deliveryAddress.trim(),
                rzpOrderRef,
                rzpPayId,
                MarketplaceOrder.PAYMENT_STATUS_SUCCESS,
                MarketplaceOrder.ORDER_STATUS_CONFIRMED,
                Instant.now().toString());
        return orderDao.saveVerifiedOrder(order, s.getIdToken())
                .thenApply(saved -> "CONFIRMED (Saved to Firebase orders/" + saved.getOrderId() + ")");
    }

    private synchronized void startPolling(Runnable checkAction) {
        stopPolling();
        poller = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "jeevmitra-razorpay-poller");
            t.setDaemon(true);
            return t;
        });
        pollTask = poller.scheduleAtFixedRate(() -> {
            if (paidHandled.get()) {
                stopPolling();
                return;
            }
            Platform.runLater(checkAction);
        }, 4, 4, TimeUnit.SECONDS);
    }

    public synchronized void stopPolling() {
        if (pollTask != null) {
            pollTask.cancel(false);
            pollTask = null;
        }
        if (poller != null) {
            poller.shutdownNow();
            poller = null;
        }
    }

    private static String buildBasicAuthHeader() {
        String[] creds = resolveCredentials();
        String keyId = creds[0];
        String keySecret = creds[1];
        if (keyId.isBlank() || keySecret.isBlank()) {
            throw new IllegalStateException(
                    "Razorpay credentials are not configured. Set RAZORPAY_KEY_ID & RAZORPAY_KEY_SECRET "
                            + "or create jeevmitra/razorpay.properties.");
        }
        String credentials = keyId + ":" + keySecret;
        return "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Loads Razorpay credentials cleanly as a single matched pair (never mixes
     * keyId
     * from one source with keySecret from another) in priority order:
     * 1. Environment variables (RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET)
     * 2. JVM system properties (-DRAZORPAY_KEY_ID, -DRAZORPAY_KEY_SECRET)
     * 3. Local untracked file: razorpay.properties / jeevmitra/razorpay.properties
     * /
     * payment-backend/razorpay.properties (keys: razorpay.key.id,
     * razorpay.key.secret)
     * 4. Fallback constants in this single class
     * Never prints or logs the actual key or secret values.
     */
    private static String[] resolveCredentials() {
        String envId = cleanCredential(System.getenv("RAZORPAY_KEY_ID"));
        String envSec = cleanCredential(System.getenv("RAZORPAY_KEY_SECRET"));
        if (!envId.isBlank() && !envSec.isBlank()) {
            logCredentialSource("env", envId, envSec);
            return new String[] { envId, envSec };
        }

        String sysId = cleanCredential(System.getProperty("RAZORPAY_KEY_ID"));
        String sysSec = cleanCredential(System.getProperty("RAZORPAY_KEY_SECRET"));
        if (!sysId.isBlank() && !sysSec.isBlank()) {
            logCredentialSource("system-property", sysId, sysSec);
            return new String[] { sysId, sysSec };
        }

        LoadedProps loaded = loadLocalProperties();
        String propId = cleanCredential(loaded.props().getProperty("razorpay.key.id"));
        String propSec = cleanCredential(loaded.props().getProperty("razorpay.key.secret"));
        if (!propId.isBlank() && !propSec.isBlank()) {
            logCredentialSource("file:" + loaded.path(), propId, propSec);
            return new String[] { propId, propSec };
        }

        String defId = cleanCredential(DEFAULT_KEY_ID);
        String defSec = cleanCredential(DEFAULT_KEY_SECRET);
        logCredentialSource("default-constant (Razorpay.java)", defId, defSec);
        return new String[] { defId, defSec };
    }

    private static void logCredentialSource(String source, String keyId, String keySecret) {
        System.out.println("[Razorpay] Credential source=" + source
                + " | keyIdPresent=" + !keyId.isBlank()
                + " | keySecretPresent=" + !keySecret.isBlank());
    }

    private static LoadedProps loadLocalProperties() {
        Properties props = new Properties();
        String[] paths = {
                "razorpay.properties",
                "jeevmitra/razorpay.properties",
                "payment-backend/razorpay.properties"
        };
        for (String p : paths) {
            File f = new File(p);
            if (f.isFile()) {
                try (InputStream in = new FileInputStream(f)) {
                    props.load(in);
                    return new LoadedProps(p, props);
                } catch (Exception ignored) {
                }
            }
        }
        return new LoadedProps("none", props);
    }

    private static String cleanCredential(String value) {
        if (value == null)
            return "";
        String t = value.trim();
        if (t.isBlank() || t.contains("REPLACE_WITH_") || t.contains("YOUR_RAZORPAY_")) {
            return "";
        }
        return t;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static boolean isTestModeLimitError(String msg) {
        if (msg == null || msg.isBlank())
            return false;
        String lower = msg.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("test mode limit")
                || lower.contains("test mode") && lower.contains("limit")
                || lower.contains("limit reached") && lower.contains("test");
    }

    private boolean promptDemoFallbackDialog(String errorMsg) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Razorpay Test Mode Limit Reached");
        alert.setHeaderText("Razorpay rejected the request (Test Mode limit reached)");
        alert.setContentText(errorMsg
                + "\n\nFor a college/project demo ONLY, would you like to continue using "
                + "Demo / Simulated Payment Mode?\n(No real money is charged, and the payment ID "
                + "is clearly marked as SIM-DEMO-...)");
        ButtonType demoBtn = new ButtonType("Use Demo Payment Mode", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelBtn = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(demoBtn, cancelBtn);
        return alert.showAndWait().filter(b -> b == demoBtn).isPresent();
    }

    private void completeSimulatedDemoPayment(
            TextField amountField,
            double prefilledAmount,
            String productId,
            String productName,
            int unitPriceInr,
            int quantity,
            String deliveryAddress,
            Button payButton,
            Button reopenLinkBtn,
            Button verifyBtn,
            ProgressIndicator spinner,
            Label statusLabel) {
        if (!paidHandled.compareAndSet(false, true))
            return;
        stopPolling();
        spinner.setVisible(false);
        spinner.setManaged(false);
        payButton.setDisable(true);
        reopenLinkBtn.setVisible(false);
        reopenLinkBtn.setManaged(false);
        verifyBtn.setVisible(false);
        verifyBtn.setManaged(false);

        double finalAmt = parseAmountSafe(amountField.getText(), prefilledAmount);
        int totalInr = (int) Math.round(finalAmt);
        String orderId = generateOrderId();
        String demoRef = "SIM-DEMO-" + orderId.replace("JM-ORD-", "");

        statusLabel.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:#15803D;");
        statusLabel.setText("✔ Demo/Simulated Payment (" + demoRef + ") — saving order " + orderId + "...");

        saveOrderToFirestoreIfSignedIn(
                orderId, productId, productName, unitPriceInr > 0 ? unitPriceInr : totalInr,
                Math.max(1, quantity), totalInr, deliveryAddress, demoRef, demoRef)
                .whenComplete((savedMsg, saveErr) -> Platform.runLater(() -> {
                    if (saveErr != null) {
                        statusLabel.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#92400E;");
                        statusLabel.setText("✔ Demo Payment (" + demoRef + ") completed (Firestore save skipped: "
                                + safeMsg(saveErr) + ")");
                        showAlert(Alert.AlertType.WARNING, "Demo Payment Completed — Save Warning",
                                "Simulated Demo Payment completed (NO real Razorpay charge).\n"
                                        + "Demo Payment ID: " + demoRef
                                        + "\nAmount: ₹" + String.format("%,d", totalInr)
                                        + "\n\nNote: Could not save to Firestore:\n" + safeMsg(saveErr));
                    } else {
                        statusLabel.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:#15803D;");
                        statusLabel.setText("✔ Demo Payment Successful & Order Placed! (" + orderId + ")");
                        showAlert(Alert.AlertType.INFORMATION, "Demo / Simulated Payment Successful",
                                "NOTE: Completed in Demo / Simulated Mode because Razorpay returned Test Mode limit reached.\n"
                                        + "No real money was charged.\n\n"
                                        + "Order ID: " + orderId
                                        + "\nProduct: " + (productName == null ? "Marketplace Order" : productName)
                                        + " × " + Math.max(1, quantity)
                                        + "\nTotal Amount: ₹" + String.format("%,d", totalInr)
                                        + "\nDemo Payment ID: " + demoRef
                                        + "\nStatus: " + savedMsg);
                    }
                }));
    }

    private static String extractRazorpayError(int statusCode, String body) {
        String desc = "";
        try {
            JsonObject json = JsonParser.parseString(body).getAsJsonObject();
            if (json.has("error") && json.get("error").isJsonObject()) {
                JsonObject err = json.getAsJsonObject("error");
                if (err.has("description")) {
                    desc = err.get("description").getAsString();
                }
            }
        } catch (Exception ignored) {
        }
        if (isTestModeLimitError(desc)) {
            return "Razorpay Test Mode limit reached (HTTP " + statusCode + ": " + desc + ").\n"
                    + "To use live Razorpay Test Mode again, configure a fresh Test Mode key pair in "
                    + "jeevmitra/razorpay.properties (razorpay.key.id / razorpay.key.secret) or "
                    + "RAZORPAY_KEY_ID / RAZORPAY_KEY_SECRET environment variables.";
        }
        if (statusCode == 401) {
            return "Razorpay Authentication failed (HTTP 401). Your Key ID or Key Secret is invalid, revoked, or mismatched. "
                    + "Please generate a fresh Test Mode API key pair in Razorpay Dashboard → Account & Settings → API Keys "
                    + "and save it in jeevmitra/razorpay.properties (razorpay.key.id / razorpay.key.secret).";
        }
        return desc.isBlank()
                ? "Razorpay request failed (HTTP " + statusCode + ")."
                : "Razorpay HTTP " + statusCode + ": " + desc;
    }

    private record LoadedProps(String path, Properties props) {
    }

    private static String generateOrderId() {
        StringBuilder sb = new StringBuilder("JM-ORD-");
        for (int i = 0; i < 6; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    private static double parseAmountSafe(String raw, double fallback) {
        try {
            double v = Double.parseDouble(raw.trim());
            return v > 0 ? v : fallback;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static String safeMsg(Throwable err) {
        Throwable c = err;
        while (c.getCause() != null)
            c = c.getCause();
        return c.getMessage() == null || c.getMessage().isBlank() ? c.getClass().getSimpleName() : c.getMessage();
    }

    private void openBrowser(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            } else {
                showAlert(Alert.AlertType.INFORMATION, "Open Payment Link",
                        "Open this Razorpay link in your browser:\n" + url);
            }
        } catch (Exception ex) {
            showError("Could not open browser automatically.\nCopy and open manually:\n" + url);
        }
    }

    private void showError(String message) {
        showAlert(Alert.AlertType.ERROR, "Payment Error", message);
    }

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    public record PaymentLinkCreated(String id, String shortUrl) {
    }

    public record PaymentLinkStatus(String status, String paymentId) {
    }
}
