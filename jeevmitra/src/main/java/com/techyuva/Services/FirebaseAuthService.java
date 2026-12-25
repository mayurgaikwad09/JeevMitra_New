package com.techyuva.Services;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.techyuva.config.FirebaseConfig;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.regex.Pattern;

/**
 * Handles Email/Password authentication via the Firebase Authentication REST API.
 * Uses asynchronous java.net.http.HttpClient calls; callers updating JavaFX UI
 * controls must wrap UI updates in Platform.runLater(...).
 */
public class FirebaseAuthService {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);
    private static final long DEFAULT_EXPIRES_IN_SECONDS = 3600L;

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$"
    );

    private static final HttpClient SHARED_CLIENT = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final HttpClient client;
    private final Gson gson = new Gson();

    public FirebaseAuthService() {
        this(SHARED_CLIENT);
    }

    public FirebaseAuthService(HttpClient client) {
        this.client = client != null ? client : SHARED_CLIENT;
    }

    /**
     * Registers a new user with email and password via Firebase signUp.
     */
    public CompletableFuture<AuthResponse> register(String email, String password) {
        return register(null, email, password);
    }

    /**
     * Registers a new user with optional display name, email, and password via Firebase signUp.
     * If a non-blank fullName is provided, attempts to persist it via Firebase's update endpoint.
     */
    public CompletableFuture<AuthResponse> register(String fullName, String email, String password) {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        String safePassword = password == null ? "" : password;
        String normalizedName = fullName == null ? "" : fullName.trim();

        String validationError = validateCredentials(normalizedEmail, safePassword, true);
        if (validationError != null) {
            return CompletableFuture.failedFuture(new AuthException("VALIDATION_ERROR", validationError));
        }

        JsonObject body = new JsonObject();
        body.addProperty("email", normalizedEmail);
        body.addProperty("password", safePassword);
        body.addProperty("returnSecureToken", true);

        return sendAuthRequest("signUp", body)
                .thenCompose(auth -> {
                    if (normalizedName.isEmpty() || auth.getIdToken() == null || auth.getIdToken().isBlank()) {
                        return CompletableFuture.completedFuture(auth);
                    }
                    return updateDisplayName(auth, normalizedName);
                });
    }

    /**
     * Signs in an existing user with email and password via Firebase signInWithPassword.
     */
    public CompletableFuture<AuthResponse> login(String email, String password) {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        String safePassword = password == null ? "" : password;

        String validationError = validateCredentials(normalizedEmail, safePassword, false);
        if (validationError != null) {
            return CompletableFuture.failedFuture(new AuthException("VALIDATION_ERROR", validationError));
        }

        JsonObject body = new JsonObject();
        body.addProperty("email", normalizedEmail);
        body.addProperty("password", safePassword);
        body.addProperty("returnSecureToken", true);

        return sendAuthRequest("signInWithPassword", body);
    }

    /**
     * Sends a Firebase password reset email via the sendOobCode endpoint.
     */
    public CompletableFuture<Void> sendPasswordResetEmail(String email) {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (normalizedEmail.isEmpty()) {
            return CompletableFuture.failedFuture(
                    new AuthException("VALIDATION_ERROR", "Please enter your email address."));
        }
        if (!isValidEmail(normalizedEmail)) {
            return CompletableFuture.failedFuture(
                    new AuthException("VALIDATION_ERROR", "Please enter a valid email address."));
        }

        JsonObject body = new JsonObject();
        body.addProperty("requestType", "PASSWORD_RESET");
        body.addProperty("email", normalizedEmail);

        HttpRequest request;
        try {
            request = buildPostRequest("sendOobCode", body);
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(
                    new AuthException("CONFIG_ERROR", ex.getMessage(), ex));
        } catch (Exception ex) {
            return CompletableFuture.failedFuture(
                    new AuthException("REQUEST_ERROR", "Could not prepare password reset request.", ex));
        }

        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenAccept(response -> {
                    if (response.statusCode() >= 200 && response.statusCode() < 300) {
                        return;
                    }
                    JsonObject result = parseJsonObjectSafely(response.body());
                    String errorCode = extractFirebaseErrorCode(result);
                    throw new AuthException(errorCode, mapFirebaseError(errorCode));
                })
                .exceptionally(ex -> {
                    Throwable cause = unwrapCause(ex);
                    if (cause instanceof AuthException) {
                        throw (AuthException) cause;
                    }
                    throw translateNetworkException(cause);
                });
    }

    private CompletableFuture<AuthResponse> updateDisplayName(AuthResponse auth, String displayName) {
        JsonObject body = new JsonObject();
        body.addProperty("idToken", auth.getIdToken());
        body.addProperty("displayName", displayName);
        body.addProperty("returnSecureToken", false);

        HttpRequest request;
        try {
            request = buildPostRequest("update", body);
        } catch (Exception ex) {
            return CompletableFuture.completedFuture(auth.withDisplayName(displayName));
        }

        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> auth.withDisplayName(displayName))
                .exceptionally(ex -> auth.withDisplayName(displayName));
    }

    private CompletableFuture<AuthResponse> sendAuthRequest(String endpoint, JsonObject body) {
        HttpRequest request;
        try {
            request = buildPostRequest(endpoint, body);
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(
                    new AuthException("CONFIG_ERROR", ex.getMessage(), ex)
            );
        } catch (Exception ex) {
            return CompletableFuture.failedFuture(
                    new AuthException("REQUEST_ERROR", "Could not prepare authentication request.", ex)
            );
        }

        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> handleAuthResponse(response.statusCode(), response.body()))
                .exceptionally(ex -> {
                    Throwable cause = unwrapCause(ex);
                    if (cause instanceof AuthException) {
                        throw (AuthException) cause;
                    }
                    throw translateNetworkException(cause);
                });
    }

    private HttpRequest buildPostRequest(String endpoint, JsonObject body) {
        String apiKey = FirebaseConfig.getApiKey();
        String url = FirebaseConfig.AUTH_URL + endpoint + "?key=" + apiKey;

        return HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                .build();
    }

    public static AuthResponse handleAuthResponse(int statusCode, String responseBody) {
        JsonObject result = parseJsonObjectSafely(responseBody);

        if (statusCode >= 200 && statusCode < 300) {
            if (result == null) {
                throw new AuthException(
                        "INVALID_RESPONSE",
                        "Received an invalid response from the authentication server."
                );
            }
            return AuthResponse.fromJson(result);
        }

        String errorCode = extractFirebaseErrorCode(result);
        String userMessage = mapFirebaseError(errorCode);
        System.err.println("[FirebaseAuthService] Auth request failed: HTTP "
                + statusCode + " | code=" + sanitizeForLog(errorCode));
        throw new AuthException(errorCode, userMessage);
    }

    private static String sanitizeForLog(String value) {
        if (value == null || value.isBlank()) {
            return "UNKNOWN_ERROR";
        }
        String trimmed = value.trim();
        int space = trimmed.indexOf(' ');
        return space > 0 ? trimmed.substring(0, space) : trimmed;
    }

    public static JsonObject parseJsonObjectSafely(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) {
            return null;
        }
        try {
            JsonElement parsed = JsonParser.parseString(rawBody);
            return parsed != null && parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        } catch (JsonSyntaxException | IllegalStateException ex) {
            return null;
        }
    }

    public static String extractFirebaseErrorCode(JsonObject result) {
        if (result == null || !result.has("error")) {
            return "UNKNOWN_ERROR";
        }
        JsonElement errorElement = result.get("error");
        if (errorElement == null || !errorElement.isJsonObject()) {
            return "UNKNOWN_ERROR";
        }
        JsonObject errorObj = errorElement.getAsJsonObject();
        if (!errorObj.has("message") || errorObj.get("message").isJsonNull()) {
            return "UNKNOWN_ERROR";
        }
        JsonElement messageElement = errorObj.get("message");
        if (!messageElement.isJsonPrimitive() || !messageElement.getAsJsonPrimitive().isString()) {
            return "UNKNOWN_ERROR";
        }
        String rawMessage = messageElement.getAsString().trim();
        return rawMessage.isEmpty() ? "UNKNOWN_ERROR" : rawMessage;
    }

    public static String mapFirebaseError(String errorCode) {
        if (errorCode == null || errorCode.isBlank()) {
            return "Authentication failed. Please try again.";
        }

        String normalized = errorCode.trim().toUpperCase();
        // Firebase can append details like "WEAK_PASSWORD : Password should be at least 6 characters"
        String baseCode = normalized.split("[\\s:]+", 2)[0];

        return switch (baseCode) {
            case "EMAIL_EXISTS" ->
                    "An account with this email already exists. Please log in instead.";
            case "INVALID_EMAIL" ->
                    "Please enter a valid email address.";
            case "INVALID_PASSWORD" ->
                    "Incorrect password. Please try again.";
            case "INVALID_LOGIN_CREDENTIALS" ->
                    "Invalid email or password. Please check your credentials and try again.";
            case "EMAIL_NOT_FOUND" ->
                    "No account was found for this email address.";
            case "USER_DISABLED" ->
                    "This account has been disabled. Please contact support.";
            case "TOO_MANY_ATTEMPTS_TRY_LATER" ->
                    "Too many failed attempts. Please wait a few minutes and try again.";
            case "WEAK_PASSWORD" ->
                    "Password is too weak. Please use at least 6 characters.";
            case "MISSING_EMAIL" ->
                    "Please enter your email address.";
            case "MISSING_PASSWORD" ->
                    "Please enter your password.";
            case "OPERATION_NOT_ALLOWED" ->
                    "Email/Password sign-in is not enabled in Firebase Authentication.";
            case "API_KEY_INVALID", "INVALID_API_KEY" ->
                    "Firebase API configuration is invalid. Please check firebase.properties.";
            default ->
                    "Authentication failed (" + baseCode + "). Please try again.";
        };
    }

    public static boolean isValidEmail(String email) {
        if (email == null) {
            return false;
        }
        return EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    public static String validateCredentials(String email, String password, boolean checkMinLength) {
        String trimmedEmail = email == null ? "" : email.trim();
        if (trimmedEmail.isEmpty()) {
            return "Please enter your email address.";
        }
        if (!isValidEmail(trimmedEmail)) {
            return "Please enter a valid email address.";
        }
        if (password == null || password.isEmpty()) {
            return "Please enter your password.";
        }
        if (checkMinLength && password.length() < 6) {
            return "Password must be at least 6 characters long.";
        }
        return null;
    }

    private static AuthException translateNetworkException(Throwable cause) {
        if (cause instanceof HttpTimeoutException) {
            return new AuthException(
                    "TIMEOUT",
                    "The request timed out. Please check your internet connection and try again.",
                    cause
            );
        }
        if (cause instanceof ConnectException
                || cause instanceof UnknownHostException
                || cause instanceof UnresolvedAddressException
                || cause instanceof IOException) {
            return new AuthException(
                    "NETWORK_ERROR",
                    "Unable to reach the authentication server. Please check your internet connection and try again.",
                    cause
            );
        }
        return new AuthException(
                "UNEXPECTED_ERROR",
                "An unexpected error occurred during authentication. Please try again.",
                cause
        );
    }

    private static Throwable unwrapCause(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    /**
     * Converts any Throwable from a CompletableFuture into a clean user-facing message.
     */
    public static String extractUserMessage(Throwable throwable) {
        Throwable cause = unwrapCause(throwable);
        if (cause instanceof AuthException authEx) {
            return authEx.getMessage();
        }
        if (cause != null && cause.getMessage() != null && !cause.getMessage().isBlank()) {
            return cause.getMessage();
        }
        return "Authentication failed. Please try again.";
    }

    private static String getStringOrNull(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return null;
        }
        JsonElement el = obj.get(key);
        if (!el.isJsonPrimitive()) {
            return null;
        }
        String value = el.getAsString();
        return value == null || value.isBlank() ? null : value;
    }

    private static long parseExpiresIn(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_EXPIRES_IN_SECONDS;
        }
        try {
            long parsed = Long.parseLong(raw.trim());
            return parsed > 0 ? parsed : DEFAULT_EXPIRES_IN_SECONDS;
        } catch (NumberFormatException ex) {
            return DEFAULT_EXPIRES_IN_SECONDS;
        }
    }

    /**
     * Typed exception carrying the Firebase error code and a user-friendly message.
     */
    public static class AuthException extends RuntimeException {
        private final String errorCode;

        public AuthException(String errorCode, String message) {
            super(message);
            this.errorCode = errorCode != null ? errorCode : "UNKNOWN_ERROR";
        }

        public AuthException(String errorCode, String message, Throwable cause) {
            super(message, cause);
            this.errorCode = errorCode != null ? errorCode : "UNKNOWN_ERROR";
        }

        public String getErrorCode() {
            return errorCode;
        }
    }

    /**
     * Immutable Firebase authentication response with redacted toString().
     */
    public static final class AuthResponse {
        private final String idToken;
        private final String refreshToken;
        private final String localId;
        private final String email;
        private final long expiresInSeconds;
        private final String displayName;

        public AuthResponse(
                String idToken,
                String refreshToken,
                String localId,
                String email,
                long expiresInSeconds,
                String displayName
        ) {
            this.idToken = idToken;
            this.refreshToken = refreshToken;
            this.localId = localId;
            this.email = email;
            this.expiresInSeconds = expiresInSeconds > 0 ? expiresInSeconds : DEFAULT_EXPIRES_IN_SECONDS;
            this.displayName = displayName;
        }

        public static AuthResponse fromJson(JsonObject json) {
            String idToken = getStringOrNull(json, "idToken");
            String refreshToken = getStringOrNull(json, "refreshToken");
            String localId = getStringOrNull(json, "localId");
            String email = getStringOrNull(json, "email");
            long expiresIn = parseExpiresIn(getStringOrNull(json, "expiresIn"));
            String displayName = getStringOrNull(json, "displayName");

            if (localId == null || idToken == null) {
                throw new AuthException(
                        "INVALID_RESPONSE",
                        "Authentication succeeded, but required session fields were missing."
                );
            }

            return new AuthResponse(idToken, refreshToken, localId, email, expiresIn, displayName);
        }

        public AuthResponse withDisplayName(String newDisplayName) {
            return new AuthResponse(
                    this.idToken,
                    this.refreshToken,
                    this.localId,
                    this.email,
                    this.expiresInSeconds,
                    newDisplayName
            );
        }

        public String getIdToken() {
            return idToken;
        }

        public String getRefreshToken() {
            return refreshToken;
        }

        public String getLocalId() {
            return localId;
        }

        public String getEmail() {
            return email;
        }

        public long getExpiresInSeconds() {
            return expiresInSeconds;
        }

        public String getDisplayName() {
            return displayName;
        }

        /**
         * Reads a boolean custom claim from the Firebase-issued ID token JWT payload.
         * Server-side enforcement remains in Cloud Firestore Security Rules.
         */
        public boolean hasBooleanClaimTrue(String claimKey) {
            if (idToken == null || claimKey == null || claimKey.isBlank()) {
                return false;
            }
            String[] parts = idToken.split("\\.");
            if (parts.length < 2) {
                return false;
            }
            try {
                byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
                String payloadJson = new String(decoded, StandardCharsets.UTF_8);
                JsonObject claims = parseJsonObjectSafely(payloadJson);
                if (claims == null || !claims.has(claimKey) || !claims.get(claimKey).isJsonPrimitive()) {
                    return false;
                }
                return claims.get(claimKey).getAsJsonPrimitive().isBoolean()
                        && claims.get(claimKey).getAsBoolean();
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }

        /**
         * Returns true when the Firebase ID token carries the trusted custom claim admin: true.
         */
        public boolean hasAdminClaim() {
            return hasBooleanClaimTrue("admin");
        }

        @Override
        public String toString() {
            return "AuthResponse{localId='" + localId + "', email='" + email
                    + "', expiresInSeconds=" + expiresInSeconds + ", tokens=[REDACTED]}";
        }
    }
}
