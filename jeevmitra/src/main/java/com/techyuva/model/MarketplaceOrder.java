package com.techyuva.model;

/**
 * Represents a verified, paid Marketplace order stored in Firestore collection: orders.
 * Never contains the Razorpay Secret Key or raw card/UPI credentials.
 */
public class MarketplaceOrder {

    public static final String COLLECTION_ORDERS = "orders";
    public static final String PAYMENT_STATUS_SUCCESS = "SUCCESS";
    public static final String ORDER_STATUS_CONFIRMED = "CONFIRMED";

    private String orderId;
    private String userId;
    private String customerName;
    private String customerEmail;
    private String productName;
    private String productId;
    private int productPrice;
    private int quantity;
    private int totalAmount;
    private String deliveryAddress;
    private String razorpayOrderId;
    private String razorpayPaymentId;
    private String paymentStatus;
    private String orderStatus;
    private String orderDateTime;

    public MarketplaceOrder() {}

    public MarketplaceOrder(
            String orderId,
            String userId,
            String customerName,
            String customerEmail,
            String productName,
            String productId,
            int productPrice,
            int quantity,
            int totalAmount,
            String deliveryAddress,
            String razorpayOrderId,
            String razorpayPaymentId,
            String paymentStatus,
            String orderStatus,
            String orderDateTime
    ) {
        this.orderId = safe(orderId);
        this.userId = safe(userId);
        this.customerName = safe(customerName);
        this.customerEmail = safe(customerEmail);
        this.productName = safe(productName);
        this.productId = safe(productId);
        this.productPrice = productPrice;
        this.quantity = quantity;
        this.totalAmount = totalAmount;
        this.deliveryAddress = safe(deliveryAddress);
        this.razorpayOrderId = safe(razorpayOrderId);
        this.razorpayPaymentId = safe(razorpayPaymentId);
        this.paymentStatus = safe(paymentStatus);
        this.orderStatus = safe(orderStatus);
        this.orderDateTime = safe(orderDateTime);
    }

    public String getOrderId() { return orderId; }
    public String getUserId() { return userId; }
    public String getCustomerName() { return customerName; }
    public String getCustomerEmail() { return customerEmail; }
    public String getProductName() { return productName; }
    public String getProductId() { return productId; }
    public int getProductPrice() { return productPrice; }
    public int getQuantity() { return quantity; }
    public int getTotalAmount() { return totalAmount; }
    public String getDeliveryAddress() { return deliveryAddress; }
    public String getRazorpayOrderId() { return razorpayOrderId; }
    public String getRazorpayPaymentId() { return razorpayPaymentId; }
    public String getPaymentStatus() { return paymentStatus; }
    public String getOrderStatus() { return orderStatus; }
    public String getOrderDateTime() { return orderDateTime; }
    public void setOrderDateTime(String orderDateTime) { this.orderDateTime = safe(orderDateTime); }

    private static String safe(String s) { return s == null ? "" : s.trim(); }
}
