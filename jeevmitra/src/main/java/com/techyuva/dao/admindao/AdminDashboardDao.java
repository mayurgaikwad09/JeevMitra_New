package com.techyuva.dao.admindao;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.FirestoreUserService.ProfileException;
import com.techyuva.config.FirebaseConfig;
import com.techyuva.model.UserProfile;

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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Admin DAO for reading registered users and updating account status in Firestore.
 * Reuses FirebaseConfig and FirestoreUserService error handling.
 */
public class AdminDashboardDao {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final Gson gson = new Gson();

    public CompletableFuture<List<UserProfile>> fetchAllUsers(String idToken) {
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in as Admin to load users."));
        }
        String url;
        try {
            url = FirebaseConfig.getFirestoreCollectionUrl(UserProfile.COLLECTION_USERS) + "?pageSize=300";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + idToken)
                .GET()
                .build();

        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(resp.body());
                        List<UserProfile> users = new ArrayList<>();
                        if (json != null && json.has("documents") && json.get("documents").isJsonArray()) {
                            for (JsonElement el : json.getAsJsonArray("documents")) {
                                if (el == null || !el.isJsonObject()) continue;
                                JsonObject doc = el.getAsJsonObject();
                                String docName = doc.has("name") && doc.get("name").isJsonPrimitive()
                                        ? doc.get("name").getAsString() : "";
                                String uid = docName.contains("/")
                                        ? docName.substring(docName.lastIndexOf('/') + 1) : docName;
                                users.add(FirestoreUserService.fromFirestoreDocument(uid, doc));
                            }
                        }
                        users.sort(Comparator.comparing(
                                u -> u.getDisplayName() == null ? "" : u.getDisplayName().toLowerCase()));
                        return users;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "fetchAllUsers(users)", resp.statusCode(), resp.body(),
                            "Could not load users from Firebase.");
                })
                .exceptionally(ex -> {
                    throw translateThrowable(ex);
                });
    }

    public CompletableFuture<Void> updateUserStatus(String uid, String newStatus, String idToken) {
        if (isBlank(uid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REQUEST", "Missing user UID or Admin token."));
        }
        String url;
        try {
            url = FirebaseConfig.getFirestoreDocumentUrl(UserProfile.COLLECTION_USERS, uid)
                    + "?updateMask.fieldPaths=status";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fields = new JsonObject();
        JsonObject statusWrap = new JsonObject();
        statusWrap.addProperty("stringValue", newStatus == null ? "active" : newStatus.trim().toLowerCase());
        fields.add("status", statusWrap);
        JsonObject body = new JsonObject();
        body.add("fields", fields);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + idToken)
                .method("PATCH", HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                .build();

        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        return (Void) null;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "updateUserStatus(" + uid + ")", resp.statusCode(), resp.body(),
                            "Could not update user account status.");
                })
                .exceptionally(ex -> {
                    throw translateThrowable(ex);
                });
    }

    private ProfileException translateThrowable(Throwable ex) {
        Throwable cause = ex;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof ProfileException pe) return pe;
        if (cause instanceof HttpTimeoutException) {
            return new ProfileException("TIMEOUT", "Request timed out. Check your internet connection.", cause);
        }
        if (cause instanceof ConnectException || cause instanceof UnknownHostException
                || cause instanceof UnresolvedAddressException || cause instanceof IOException) {
            return new ProfileException("NETWORK_ERROR", "Unable to reach Firebase. Check your internet connection.", cause);
        }
        return new ProfileException("UNEXPECTED_ERROR", "An unexpected Firebase error occurred.", cause);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
