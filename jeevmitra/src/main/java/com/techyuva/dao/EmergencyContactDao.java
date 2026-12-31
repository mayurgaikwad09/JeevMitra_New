package com.techyuva.dao;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.FirestoreUserService.ProfileException;
import com.techyuva.Services.SessionManager;
import com.techyuva.config.FirebaseConfig;
import com.techyuva.model.EmergencyContact;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Data Access Object for managing the authenticated user's personal emergency contact
 * inside their own Firestore profile document: users/{uid}
 *
 * Fields stored on users/{uid}:
 * - emergencyContactName  (stringValue)
 * - emergencyContactPhone (stringValue)
 *
 * Protected user fields (uid, email, role, status, accountStatus, approvalStatus,
 * createdAt, etc.) are never modified because every write uses an explicit updateMask.
 * Per-user privacy is enforced automatically by existing firestore.rules match /users/{uid}.
 */
public class EmergencyContactDao {

    public static final String FIELD_CONTACT_NAME = "emergencyContactName";
    public static final String FIELD_CONTACT_PHONE = "emergencyContactPhone";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    private static final HttpClient SHARED_CLIENT = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final HttpClient client;
    private final Gson gson = new Gson();

    public EmergencyContactDao() {
        this(SHARED_CLIENT);
    }

    public EmergencyContactDao(HttpClient client) {
        this.client = client != null ? client : SHARED_CLIENT;
    }

    /**
     * Fetches the currently authenticated user's emergency contact from users/{uid}.
     * Completes with null if no emergency contact has been saved yet.
     */
    public CompletableFuture<EmergencyContact> fetchEmergencyContact() {
        SessionManager session = SessionManager.getInstance();
        return fetchEmergencyContact(session.getCurrentUser(), session.getIdToken());
    }

    /**
     * Fetches the specified user's emergency contact from users/{uid} using their ID token.
     * Completes with null if the user has not saved an emergency contact.
     */
    public CompletableFuture<EmergencyContact> fetchEmergencyContact(String uid, String idToken) {
        if (isBlank(uid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in to load your emergency contact."));
        }

        String url;
        try {
            url = FirebaseConfig.getFirestoreDocumentUrl(UserProfile.COLLECTION_USERS, uid);
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + idToken)
                .GET()
                .build();

        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    int status = resp.statusCode();
                    if (status >= 200 && status < 300) {
                        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(resp.body());
                        if (json == null) {
                            throw new ProfileException("INVALID_RESPONSE",
                                    "Received an invalid response while loading your emergency contact.");
                        }
                        return fromUserDocument(uid, json);
                    }
                    if (status == 404) {
                        return null;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "fetchEmergencyContact(" + UserProfile.COLLECTION_USERS + "/" + uid + ")",
                            status, resp.body(), "Could not load your emergency contact.");
                })
                .exceptionally(this::rethrowFriendly);
    }

    /**
     * Saves or updates emergencyContactName and emergencyContactPhone on users/{uid}.
     */
    public CompletableFuture<EmergencyContact> saveEmergencyContact(EmergencyContact contact) {
        SessionManager session = SessionManager.getInstance();
        return saveEmergencyContact(session.getCurrentUser(), contact, session.getIdToken());
    }

    /**
     * Saves or updates emergencyContactName and emergencyContactPhone on users/{uid}
     * using an explicit Firestore updateMask so no other profile fields are touched.
     */
    public CompletableFuture<EmergencyContact> saveEmergencyContact(
            String uid, EmergencyContact contact, String idToken) {
        if (isBlank(uid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in to save your emergency contact."));
        }
        if (contact == null) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_CONTACT", "Emergency contact details cannot be null."));
        }

        return patchUserEmergencyFields(
                uid,
                contact.getContactName(),
                contact.getPhoneNumber(),
                idToken,
                "saveEmergencyContact(" + UserProfile.COLLECTION_USERS + "/" + uid + ")"
        );
    }

    /**
     * Removes the authenticated user's emergency contact from users/{uid} by clearing
     * emergencyContactName and emergencyContactPhone.
     */
    public CompletableFuture<Void> removeEmergencyContact() {
        SessionManager session = SessionManager.getInstance();
        return removeEmergencyContact(session.getCurrentUser(), session.getIdToken());
    }

    public CompletableFuture<Void> removeEmergencyContact(String uid, String idToken) {
        if (isBlank(uid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in to remove your emergency contact."));
        }
        return patchUserEmergencyFields(
                uid,
                "",
                "",
                idToken,
                "removeEmergencyContact(" + UserProfile.COLLECTION_USERS + "/" + uid + ")"
        ).thenApply(ignored -> null);
    }

    private CompletableFuture<EmergencyContact> patchUserEmergencyFields(
            String uid,
            String contactName,
            String phoneNumber,
            String idToken,
            String operation
    ) {
        String url;
        try {
            url = FirebaseConfig.getFirestoreDocumentUrl(UserProfile.COLLECTION_USERS, uid)
                    + "?updateMask.fieldPaths=" + FIELD_CONTACT_NAME
                    + "&updateMask.fieldPaths=" + FIELD_CONTACT_PHONE;
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject doc = toUserPatchDocument(contactName, phoneNumber);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + idToken)
                .method("PATCH", HttpRequest.BodyPublishers.ofString(gson.toJson(doc)))
                .build();

        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    int status = resp.statusCode();
                    if (status >= 200 && status < 300) {
                        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(resp.body());
                        if (json == null) {
                            throw new ProfileException("INVALID_RESPONSE",
                                    "Received an empty response while updating your emergency contact.");
                        }
                        return fromUserDocument(uid, json);
                    }
                    throw FirestoreUserService.translateHttpError(
                            operation, status, resp.body(), "Could not update your emergency contact.");
                })
                .exceptionally(this::rethrowFriendly);
    }

    /**
     * Parses emergencyContactName and emergencyContactPhone from a users/{uid} document.
     * Returns null when the user has not saved an emergency contact.
     */
    public static EmergencyContact fromUserDocument(String uid, JsonObject doc) {
        JsonObject fields = (doc != null && doc.has("fields") && doc.get("fields").isJsonObject())
                ? doc.getAsJsonObject("fields") : new JsonObject();

        String name = readString(fields, FIELD_CONTACT_NAME);
        String phone = readString(fields, FIELD_CONTACT_PHONE);

        if (isBlank(name) && isBlank(phone)) {
            return null;
        }

        return new EmergencyContact(
                uid,
                name == null ? "" : name.trim(),
                phone == null ? "" : phone.trim(),
                "Personal Emergency Contact",
                true
        );
    }

    public static JsonObject toUserPatchDocument(String contactName, String phoneNumber) {
        JsonObject fields = new JsonObject();
        putString(fields, FIELD_CONTACT_NAME, contactName);
        putString(fields, FIELD_CONTACT_PHONE, phoneNumber);

        JsonObject doc = new JsonObject();
        doc.add("fields", fields);
        return doc;
    }

    private static void putString(JsonObject fields, String key, String value) {
        JsonObject wrap = new JsonObject();
        wrap.addProperty("stringValue", value == null ? "" : value.trim());
        fields.add(key, wrap);
    }

    private static String readString(JsonObject fields, String key) {
        if (fields == null || !fields.has(key) || !fields.get(key).isJsonObject()) {
            return null;
        }
        JsonObject wrap = fields.getAsJsonObject(key);
        if (wrap.has("stringValue") && wrap.get("stringValue").isJsonPrimitive()) {
            return wrap.get("stringValue").getAsString();
        }
        return null;
    }

    private EmergencyContact rethrowFriendly(Throwable ex) {
        Throwable cause = ex;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof ProfileException pe) {
            throw pe;
        }
        if (cause instanceof HttpTimeoutException) {
            throw new ProfileException("TIMEOUT",
                    "Emergency contact request timed out. Please check your internet connection.", cause);
        }
        if (cause instanceof ConnectException
                || cause instanceof UnknownHostException
                || cause instanceof UnresolvedAddressException
                || cause instanceof IOException) {
            throw new ProfileException("NETWORK_ERROR",
                    "Unable to reach Firebase. Please check your internet connection.", cause);
        }
        throw new ProfileException("UNEXPECTED_ERROR",
                "An unexpected error occurred while accessing your emergency contact.", cause);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
