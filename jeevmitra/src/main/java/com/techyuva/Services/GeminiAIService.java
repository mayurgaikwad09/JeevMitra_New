package com.techyuva.Services;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.techyuva.config.GeminiConfig;

import java.io.File;
import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Dedicated background-async client for Google Gemini Vision + Text API.
 * Uses GeminiConfig for key loading & validation and NEVER prints or logs the API key.
 */
public class GeminiAIService {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(12);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(60);
    private static final int MAX_RETRIES = 2; // 3 total attempts for temporary HTTP 503/429
    private static final long INITIAL_BACKOFF_MS = 1500L;

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final Gson gson = new Gson();

    /**
     * Sends a text prompt plus optional pet image (JPG/JPEG/PNG) to the configured
     * vision-capable Gemini model on a background thread and completes with raw model text.
     */
    public CompletableFuture<String> generateAssessmentJson(String prompt, File imageFile) {
        final String apiKey;
        final String model;
        final String endpointUrl;
        try {
            apiKey = GeminiConfig.getApiKey();
            model = GeminiConfig.getModel();
            endpointUrl = GeminiConfig.getGenerateContentUrl();
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(ex);
        }

        return CompletableFuture.supplyAsync(() -> {
            String mimeType = null;
            String base64Image = null;
            if (imageFile != null) {
                try {
                    byte[] bytes = Files.readAllBytes(imageFile.toPath());
                    if (bytes.length == 0) {
                        throw new IllegalArgumentException("The selected image file is empty.");
                    }
                    base64Image = Base64.getEncoder().encodeToString(bytes);
                    mimeType = detectMimeType(imageFile.getName());
                } catch (IOException ex) {
                    throw new IllegalStateException("Could not read the selected image file.", ex);
                }
            }

            JsonObject body = buildRequestBody(prompt, mimeType, base64Image);
            return HttpRequest.newBuilder()
                    .uri(URI.create(endpointUrl))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                    .build();
        }).thenCompose(request -> sendWithRetry(request, model, 0))
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    private CompletableFuture<String> sendWithRetry(HttpRequest request, String model, int attempt) {
        return CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenCompose(response -> {
                    int code = response.statusCode();
                    System.out.println("[GeminiAIService] model=" + model
                            + " | attempt=" + (attempt + 1) + "/" + (MAX_RETRIES + 1)
                            + " | HTTP=" + code);
                    if (code >= 200 && code < 300) {
                        return CompletableFuture.completedFuture(extractText(response.body()));
                    }
                    if ((code == 503 || code == 429) && attempt < MAX_RETRIES) {
                        long delayMs = INITIAL_BACKOFF_MS * (1L << attempt);
                        System.out.println("[GeminiAIService] Temporary HTTP " + code
                                + " — retrying in " + delayMs + " ms...");
                        java.util.concurrent.Executor delayed = CompletableFuture.delayedExecutor(
                                delayMs, java.util.concurrent.TimeUnit.MILLISECONDS);
                        return CompletableFuture.supplyAsync(() -> null, delayed)
                                .thenCompose(ignored -> sendWithRetry(request, model, attempt + 1));
                    }
                    return CompletableFuture.failedFuture(translateHttpError(code, model, response.body()));
                });
    }

    /** Builds a Gemini REST generateContent JSON payload (text + optional inline image). */
    public static JsonObject buildRequestBody(String prompt, String mimeType, String base64Image) {
        JsonArray parts = new JsonArray();
        JsonObject textPart = new JsonObject();
        textPart.addProperty("text", prompt == null ? "" : prompt);
        parts.add(textPart);

        if (base64Image != null && !base64Image.isBlank()) {
            JsonObject inline = new JsonObject();
            inline.addProperty("mime_type", mimeType == null ? "image/jpeg" : mimeType);
            inline.addProperty("data", base64Image);
            JsonObject imgPart = new JsonObject();
            imgPart.add("inline_data", inline);
            parts.add(imgPart);
        }

        JsonObject content = new JsonObject();
        content.add("parts", parts);
        JsonArray contents = new JsonArray();
        contents.add(content);

        JsonObject genConfig = new JsonObject();
        genConfig.addProperty("responseMimeType", "application/json");
        genConfig.addProperty("temperature", 0.2);

        JsonObject body = new JsonObject();
        body.add("contents", contents);
        body.add("generationConfig", genConfig);
        return body;
    }

    /** Extracts the generated text from a Gemini generateContent JSON response. */
    public static String extractText(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            throw new IllegalStateException("Gemini returned an empty response.");
        }
        JsonObject root = FirebaseAuthService.parseJsonObjectSafely(responseBody);
        if (root == null || !root.has("candidates") || !root.get("candidates").isJsonArray()) {
            throw new IllegalStateException("Gemini returned an unexpected response format (no candidates).");
        }
        JsonArray candidates = root.getAsJsonArray("candidates");
        if (candidates.isEmpty()) {
            throw new IllegalStateException("Gemini returned no analysis result (possibly filtered by safety settings).");
        }
        JsonObject first = candidates.get(0).getAsJsonObject();
        JsonObject content = first.has("content") && first.get("content").isJsonObject()
                ? first.getAsJsonObject("content") : null;
        if (content == null || !content.has("parts") || !content.get("parts").isJsonArray()) {
            throw new IllegalStateException("Gemini returned an empty assessment.");
        }
        JsonArray parts = content.getAsJsonArray("parts");
        if (parts.isEmpty() || !parts.get(0).isJsonObject() || !parts.get(0).getAsJsonObject().has("text")) {
            throw new IllegalStateException("Gemini returned no text content.");
        }
        String text = parts.get(0).getAsJsonObject().get("text").getAsString();
        if (text == null || text.isBlank()) {
            throw new IllegalStateException("Gemini returned blank assessment text.");
        }
        return text;
    }

    private static RuntimeException translateHttpError(int code, String model, String body) {
        String detail = "";
        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(body);
        if (json != null && json.has("error") && json.get("error").isJsonObject()) {
            JsonObject err = json.getAsJsonObject("error");
            if (err.has("message") && err.get("message").isJsonPrimitive()) {
                detail = err.get("message").getAsString();
            }
        }
        if (code == 400) {
            return new IllegalStateException("Gemini rejected the request (HTTP 400). "
                    + "Please verify that your gemini.api.key in jeevmitra/ai.properties is valid "
                    + "and model '" + model + "' supports image + text input."
                    + (detail.isBlank() ? "" : "\nDetails: " + detail));
        }
        if (code == 401 || code == 403) {
            return new IllegalStateException("Gemini authentication failed (HTTP " + code + "). "
                    + "Please check your gemini.api.key in jeevmitra/ai.properties and ensure Generative Language API is enabled."
                    + (detail.isBlank() ? "" : "\nDetails: " + detail));
        }
        if (code == 404) {
            return new IllegalStateException("Gemini model '" + model + "' was not found (HTTP 404). "
                    + "Set gemini.model=gemini-3.5-flash-lite in jeevmitra/ai.properties."
                    + (detail.isBlank() ? "" : "\nDetails: " + detail));
        }
        if (code == 429) {
            return new IllegalStateException("Gemini API quota exceeded or rate limit reached (HTTP 429). "
                    + "Please wait a moment and try again, or check your Google AI Studio quota."
                    + (detail.isBlank() ? "" : "\nDetails: " + detail));
        }
        return new IllegalStateException("Gemini API error (HTTP " + code + ")."
                + (detail.isBlank() ? "" : "\nDetails: " + detail));
    }

    private static RuntimeException translateThrowable(Throwable ex) {
        Throwable cause = ex;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof IllegalStateException ise) return ise;
        if (cause instanceof IllegalArgumentException iae) return iae;
        if (cause instanceof HttpTimeoutException) {
            return new IllegalStateException("Gemini API request timed out. Please check your internet connection and try again.", cause);
        }
        if (cause instanceof ConnectException || cause instanceof UnknownHostException
                || cause instanceof UnresolvedAddressException || cause instanceof IOException) {
            return new IllegalStateException("Unable to reach Gemini API. Please check your internet connection.", cause);
        }
        return new IllegalStateException("Unexpected error while contacting Gemini API.", cause);
    }

    private static String detectMimeType(String fileName) {
        if (fileName == null) return "image/jpeg";
        String low = fileName.toLowerCase(Locale.ROOT);
        if (low.endsWith(".png")) return "image/png";
        return "image/jpeg";
    }
}
