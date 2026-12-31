package com.techyuva.view.User;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.techyuva.Services.SessionManager;
import com.techyuva.dao.MarketplaceOrderDao.BackendOrderCreated;
import com.techyuva.model.UserProfile;

import java.awt.Desktop;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Opens Razorpay's official Checkout JS (https://checkout.razorpay.com/v1/checkout.js)
 * in the user's real default browser via a temporary one-shot loopback server on 127.0.0.1.
 *
 * Advantages:
 *   - 100% compatible with modern Razorpay Test Mode cards, UPI, Netbanking & popups.
 *   - Requires NO extra JavaFX WebView module (--add-modules javafx.web).
 *   - Receives ONLY the public razorpayKeyId & server-created order_id (NEVER secret!).
 */
public final class RazorpayCheckoutLauncher {

    public interface CheckoutListener {
        void onSuccess(String razorpayOrderId, String razorpayPaymentId, String razorpaySignature);
        void onFailure(String reason);
        void onCancelled();
    }

    private RazorpayCheckoutLauncher() {}

    public static void openCheckout(BackendOrderCreated order, CheckoutListener listener) throws IOException {
        UserProfile prof = SessionManager.getInstance().getCurrentProfile();
        String custName = escapeJs(prof != null && prof.getDisplayName() != null ? prof.getDisplayName() : "");
        String custEmail = escapeJs(prof != null && prof.getEmail() != null ? prof.getEmail() : "");
        String custPhone = escapeJs(prof != null && prof.getMobileNumber() != null ? prof.getMobileNumber() : "");

        AtomicBoolean completed = new AtomicBoolean(false);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        String callbackBase = "http://127.0.0.1:" + port;

        server.createContext("/checkout", exchange -> {
            String html = buildCheckoutHtml(order, custName, custEmail, custPhone, callbackBase);
            sendHtml(exchange, 200, html);
        });

        server.createContext("/callback/success", exchange -> {
            if (completed.compareAndSet(false, true)) {
                Map<String, String> params = parseQuery(exchange.getRequestURI().getRawQuery());
                String oid = params.getOrDefault("razorpay_order_id", "");
                String pid = params.getOrDefault("razorpay_payment_id", "");
                String sig = params.getOrDefault("razorpay_signature", "");
                sendHtml(exchange, 200, statusPage("Payment Received",
                        "Verifying your payment securely with JeevMitra backend. You can close this tab and return to JeevMitra."));
                stopAsync(server);
                listener.onSuccess(oid, pid, sig);
            } else {
                sendHtml(exchange, 200, statusPage("Already Processed",
                        "This payment callback has already been received. Please return to JeevMitra."));
            }
        });

        server.createContext("/callback/failed", exchange -> {
            if (completed.compareAndSet(false, true)) {
                Map<String, String> params = parseQuery(exchange.getRequestURI().getRawQuery());
                String reason = params.getOrDefault("reason", "Payment failed or was declined.");
                sendHtml(exchange, 200, statusPage("Payment Failed",
                        "Your payment was not completed. No order was confirmed. You can close this tab and return to JeevMitra."));
                stopAsync(server);
                listener.onFailure(reason);
            } else {
                sendHtml(exchange, 200, statusPage("Already Handled", "Please return to JeevMitra."));
            }
        });

        server.createContext("/callback/cancel", exchange -> {
            if (completed.compareAndSet(false, true)) {
                sendHtml(exchange, 200, statusPage("Payment Cancelled",
                        "You cancelled Razorpay Checkout. No order was placed. You can close this tab and return to JeevMitra."));
                stopAsync(server);
                listener.onCancelled();
            } else {
                sendHtml(exchange, 200, statusPage("Already Handled", "Please return to JeevMitra."));
            }
        });

        server.start();
        String url = callbackBase + "/checkout";
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(URI.create(url));
        } else {
            stopAsync(server);
            throw new IOException("Could not open browser for Razorpay Checkout. Open manually: " + url);
        }
    }

    private static String buildCheckoutHtml(
            BackendOrderCreated order, String name, String email, String phone, String callbackBase
    ) {
        String keyId = escapeJs(order.razorpayKeyId());
        String orderId = escapeJs(order.razorpayOrderId());
        String desc = escapeJs(order.description());
        String currency = escapeJs(order.currency());
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8"/>
                  <title>JeevMitra — Razorpay Checkout</title>
                  <script src="https://checkout.razorpay.com/v1/checkout.js"></script>
                  <style>
                    body{font-family:Segoe UI,Arial,sans-serif;background:#F2FAF6;color:#073D30;display:flex;align-items:center;justify-content:center;height:100vh;margin:0}
                    .card{background:#fff;padding:28px 34px;border-radius:14px;box-shadow:0 6px 24px rgba(0,0,0,.08);text-align:center;max-width:440px}
                    button{background:#087653;color:#fff;border:none;padding:12px 22px;border-radius:8px;font-weight:bold;cursor:pointer;font-size:15px}
                    .cancel{background:#fff;color:#991B1B;border:1px solid #FCA5A5;margin-left:8px}
                  </style>
                </head>
                <body>
                  <div class="card">
                    <h2>JeevMitra Marketplace</h2>
                    <p>%s</p>
                    <h3>Total: ₹%d</h3>
                    <p style="font-size:13px;color:#547468">Opening secure Razorpay Checkout...</p>
                    <button onclick="openRzp()">Pay Now</button>
                    <button class="cancel" onclick="window.location.href='%s/callback/cancel'">Cancel</button>
                  </div>
                  <script>
                    function openRzp() {
                      var options = {
                        "key": "%s",
                        "amount": %d,
                        "currency": "%s",
                        "name": "JeevMitra",
                        "description": "%s",
                        "order_id": "%s",
                        "prefill": { "name": "%s", "email": "%s", "contact": "%s" },
                        "theme": { "color": "#087653" },
                        "handler": function (resp) {
                          window.location.href = "%s/callback/success?razorpay_order_id=" + encodeURIComponent(resp.razorpay_order_id)
                            + "&razorpay_payment_id=" + encodeURIComponent(resp.razorpay_payment_id)
                            + "&razorpay_signature=" + encodeURIComponent(resp.razorpay_signature);
                        },
                        "modal": {
                          "ondismiss": function () {
                            window.location.href = "%s/callback/cancel";
                          }
                        }
                      };
                      var rzp = new Razorpay(options);
                      rzp.on('payment.failed', function (resp) {
                        var msg = (resp && resp.error && resp.error.description) ? resp.error.description : "Payment failed";
                        window.location.href = "%s/callback/failed?reason=" + encodeURIComponent(msg);
                      });
                      rzp.open();
                    }
                    window.addEventListener('load', openRzp);
                  </script>
                </body>
                </html>
                """.formatted(
                escapeHtml(order.description()), order.amountInr(), callbackBase,
                keyId, order.amountPaise(), currency, desc, orderId,
                name, email, phone, callbackBase, callbackBase, callbackBase);
    }

    private static String statusPage(String heading, String msg) {
        return "<!DOCTYPE html><html><head><meta charset='UTF-8'><title>" + escapeHtml(heading)
                + "</title><style>body{font-family:Segoe UI,Arial,sans-serif;background:#F2FAF6;color:#073D30;"
                + "display:flex;align-items:center;justify-content:center;height:100vh;margin:0}"
                + ".card{background:#fff;padding:30px;border-radius:14px;box-shadow:0 6px 24px rgba(0,0,0,.08);"
                + "text-align:center;max-width:440px}</style></head><body><div class='card'><h2>"
                + escapeHtml(heading) + "</h2><p>" + escapeHtml(msg) + "</p></div></body></html>";
    }

    private static void sendHtml(HttpExchange ex, int status, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> map = new HashMap<>();
        if (query == null || query.isBlank()) return map;
        for (String pair : query.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                map.put(k, v);
            }
        }
        return map;
    }

    private static void stopAsync(HttpServer server) {
        Thread t = new Thread(() -> {
            try { Thread.sleep(600); } catch (InterruptedException ignored) {}
            server.stop(0);
        }, "razorpay-callback-stop");
        t.setDaemon(true);
        t.start();
    }

    private static String escapeJs(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
