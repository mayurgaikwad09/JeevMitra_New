package com.techyuva.Services;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.techyuva.config.CloudinaryConfig;

import java.io.ByteArrayOutputStream;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Uploads images to Cloudinary using an unsigned upload preset.
 * Never embeds or sends Cloudinary API keys or secrets.
 */
public class CloudinaryService {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(45);
    private static final long MAX_IMAGE_BYTES = 10L * 1024L * 1024L; // 10 MB

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "png", "jpg", "jpeg", "gif", "webp"
    );

    private static final HttpClient SHARED_CLIENT = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final HttpClient client;

    public CloudinaryService() {
        this(SHARED_CLIENT);
    }

    public CloudinaryService(HttpClient client) {
        this.client = client != null ? client : SHARED_CLIENT;
    }

    /**
     * Uploads an image file to Cloudinary under {configuredRootFolder}/{subFolder}
     * and completes with the returned HTTPS secure_url.
     */
    public CompletableFuture<String> uploadImage(File imageFile, String subFolder) {
        String validationError = validateImageFile(imageFile);
        if (validationError != null) {
            return CompletableFuture.failedFuture(
                    new CloudinaryException("INVALID_FILE", validationError));
        }

        String uploadUrl;
        String uploadPreset;
        String rootFolder;
        try {
            uploadUrl = CloudinaryConfig.getUploadUrl();
            uploadPreset = CloudinaryConfig.getUploadPreset();
            rootFolder = CloudinaryConfig.getFolder();
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(
                    new CloudinaryException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        String targetFolder = buildFolderPath(rootFolder, subFolder);

        return CompletableFuture.supplyAsync(() -> {
            try {
                byte[] fileBytes = Files.readAllBytes(imageFile.toPath());
                String boundary = "----JeevMitraBoundary" + UUID.randomUUID().toString().replace("-", "");
                byte[] multipartBody = buildMultipartBody(boundary, imageFile.getName(),
                        detectContentType(imageFile.getName()), fileBytes, uploadPreset, targetFolder);

                return HttpRequest.newBuilder()
                        .uri(URI.create(uploadUrl))
                        .timeout(REQUEST_TIMEOUT)
                        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(multipartBody))
                        .build();
            } catch (IOException ex) {
                throw new CloudinaryException("FILE_READ_ERROR",
                        "Could not read the selected image file.", ex);
            }
        }).thenCompose(request -> client.sendAsync(request, HttpResponse.BodyHandlers.ofString()))
                .thenApply(response -> parseUploadResponse(response.statusCode(), response.body()))
                .exceptionally(ex -> {
                    Throwable cause = unwrapCause(ex);
                    if (cause instanceof CloudinaryException ce) {
                        throw ce;
                    }
                    if (cause instanceof HttpTimeoutException) {
                        throw new CloudinaryException("TIMEOUT",
                                "Image upload timed out. Please check your internet connection and try again.", cause);
                    }
                    if (cause instanceof ConnectException
                            || cause instanceof UnknownHostException
                            || cause instanceof UnresolvedAddressException
                            || cause instanceof IOException) {
                        throw new CloudinaryException("NETWORK_ERROR",
                                "Unable to reach Cloudinary. Please check your internet connection.", cause);
                    }
                    throw new CloudinaryException("UPLOAD_FAILED",
                            "An unexpected error occurred while uploading the image.", cause);
                });
    }

    public static String validateImageFile(File file) {
        if (file == null) {
            return "Please select an image file.";
        }
        if (!file.exists() || !file.isFile()) {
            return "The selected image file does not exist.";
        }
        if (!file.canRead()) {
            return "The selected image file cannot be read.";
        }
        String ext = extractExtension(file.getName());
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            return "Unsupported image format. Please choose PNG, JPG, JPEG, GIF, or WEBP.";
        }
        if (file.length() <= 0) {
            return "The selected image file is empty.";
        }
        if (file.length() > MAX_IMAGE_BYTES) {
            return "Image is too large. Please select an image smaller than 10 MB.";
        }
        return null;
    }

    public static String parseUploadResponse(int statusCode, String body) {
        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(body);
        if (statusCode >= 200 && statusCode < 300) {
            String secureUrl = readString(json, "secure_url");
            if (secureUrl == null || secureUrl.isBlank()) {
                secureUrl = readString(json, "url");
            }
            if (secureUrl == null || secureUrl.isBlank()) {
                throw new CloudinaryException("INVALID_RESPONSE",
                        "Cloudinary upload succeeded, but no image URL was returned.");
            }
            return secureUrl.trim();
        }

        String errorMsg = "Image upload failed (HTTP " + statusCode + ").";
        if (json != null && json.has("error") && json.get("error").isJsonObject()) {
            String detail = readString(json.getAsJsonObject("error"), "message");
            if (detail != null && !detail.isBlank()) {
                errorMsg = "Cloudinary upload failed: " + detail;
            }
        }
        System.err.println("[CloudinaryService] HTTP " + statusCode + " | " + errorMsg);
        throw new CloudinaryException("HTTP_" + statusCode, errorMsg);
    }

    private static byte[] buildMultipartBody(
            String boundary,
            String fileName,
            String contentType,
            byte[] fileBytes,
            String uploadPreset,
            String folder
    ) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(fileBytes.length + 1024);
        String crlf = "\r\n";

        writeTextField(out, boundary, "upload_preset", uploadPreset, crlf);
        if (folder != null && !folder.isBlank()) {
            writeTextField(out, boundary, "folder", folder, crlf);
        }

        String safeFileName = sanitizeFileName(fileName);
        out.write(("--" + boundary + crlf).getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"file\"; filename=\""
                + safeFileName + "\"" + crlf).getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Type: " + contentType + crlf + crlf).getBytes(StandardCharsets.UTF_8));
        out.write(fileBytes);
        out.write(crlf.getBytes(StandardCharsets.UTF_8));
        out.write(("--" + boundary + "--" + crlf).getBytes(StandardCharsets.UTF_8));

        return out.toByteArray();
    }

    private static void writeTextField(
            ByteArrayOutputStream out, String boundary, String name, String value, String crlf
    ) throws IOException {
        out.write(("--" + boundary + crlf).getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"" + name + "\"" + crlf + crlf)
                .getBytes(StandardCharsets.UTF_8));
        out.write(value.getBytes(StandardCharsets.UTF_8));
        out.write(crlf.getBytes(StandardCharsets.UTF_8));
    }

    private static String buildFolderPath(String rootFolder, String subFolder) {
        if (subFolder == null || subFolder.isBlank()) {
            return rootFolder;
        }
        String cleanSub = subFolder.trim();
        while (cleanSub.startsWith("/")) {
            cleanSub = cleanSub.substring(1);
        }
        while (cleanSub.endsWith("/")) {
            cleanSub = cleanSub.substring(0, cleanSub.length() - 1);
        }
        return cleanSub.isEmpty() ? rootFolder : rootFolder + "/" + cleanSub;
    }

    private static String detectContentType(String fileName) {
        return switch (extractExtension(fileName)) {
            case "png" -> "image/png";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            default -> "image/jpeg";
        };
    }

    private static String extractExtension(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String sanitizeFileName(String name) {
        if (name == null || name.isBlank()) {
            return "image.jpg";
        }
        return name.replace("\"", "").replace("\r", "").replace("\n", "");
    }

    private static String readString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return null;
        }
        JsonElement el = obj.get(key);
        return el.isJsonPrimitive() ? el.getAsString() : null;
    }

    private static Throwable unwrapCause(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    public static class CloudinaryException extends RuntimeException {
        private final String errorCode;

        public CloudinaryException(String errorCode, String message) {
            super(message);
            this.errorCode = errorCode != null ? errorCode : "CLOUDINARY_ERROR";
        }

        public CloudinaryException(String errorCode, String message, Throwable cause) {
            super(message, cause);
            this.errorCode = errorCode != null ? errorCode : "CLOUDINARY_ERROR";
        }

        public String getErrorCode() {
            return errorCode;
        }
    }
}
