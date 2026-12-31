package com.techyuva.dao;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.techyuva.Services.CloudinaryService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.FirestoreRequestGuard;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.FirestoreUserService.ProfileException;
import com.techyuva.config.FirebaseConfig;
import com.techyuva.model.AdoptionListing;
import com.techyuva.model.AdoptionRequest;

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
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;

/**
 * Shared Data Access Object for Firestore collections:
 *   - adoption          (pet listings submitted by users and moderated by Admins)
 *   - adoption_requests (applications submitted by adopters)
 *
 * Uses CloudinaryService (unsigned upload preset under subfolder "adoption")
 * so only HTTPS Cloudinary image URLs are stored in Firestore.
 */
public class AdoptionDao {

    public static final String CLOUDINARY_SUBFOLDER = "adoption";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(25);

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final Gson gson = new Gson();
    private final CloudinaryService cloudinaryService;

    public AdoptionDao() {
        this(new CloudinaryService());
    }

    public AdoptionDao(CloudinaryService cloudinaryService) {
        this.cloudinaryService = cloudinaryService != null ? cloudinaryService : new CloudinaryService();
    }

    // ================= CLOUDINARY MULTI-IMAGE UPLOAD =================

    /**
     * Uploads one or more local image files sequentially to Cloudinary under
     * {rootFolder}/adoption and returns the list of HTTPS secure_urls.
     */
    public CompletableFuture<List<String>> uploadPetImages(
            List<File> files, Consumer<String> progressCallback
    ) {
        if (files == null || files.isEmpty()) {
            return CompletableFuture.completedFuture(new ArrayList<>());
        }
        CompletableFuture<List<String>> chain = CompletableFuture.completedFuture(new ArrayList<>());
        final int total = files.size();
        for (int i = 0; i < total; i++) {
            final int index = i;
            final File file = files.get(i);
            chain = chain.thenCompose(urls -> {
                if (progressCallback != null) {
                    progressCallback.accept("Uploading image " + (index + 1) + " of " + total + "...");
                }
                return cloudinaryService.uploadImage(file, CLOUDINARY_SUBFOLDER)
                        .thenApply(url -> {
                            urls.add(url);
                            return urls;
                        });
            });
        }
        return chain;
    }

    // ================= ADOPTION LISTINGS (adoption) =================

    public CompletableFuture<AdoptionListing> createListing(AdoptionListing listing, String idToken) {
        if (listing == null || isBlank(listing.getPetId()) || isBlank(listing.getOwnerId())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_LISTING", "Missing listing ID or owner UID."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in to submit a pet for adoption."));
        }

        String docName;
        String commitUrl;
        try {
            docName = buildDocumentResourceName(AdoptionListing.COLLECTION_ADOPTION, listing.getPetId());
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        listing.setStatus(AdoptionListing.STATUS_PENDING_APPROVAL);
        JsonObject fields = toListingFields(listing, true);

        JsonObject doc = new JsonObject();
        doc.addProperty("name", docName);
        doc.add("fields", fields);

        JsonObject pre = new JsonObject();
        pre.addProperty("exists", false);

        JsonArray transforms = new JsonArray();
        transforms.add(serverTimestampTransform("createdAt"));
        transforms.add(serverTimestampTransform("updatedAt"));

        JsonObject write = new JsonObject();
        write.add("update", doc);
        write.add("currentDocument", pre);
        write.add("updateTransforms", transforms);

        JsonArray writes = new JsonArray();
        writes.add(write);
        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest req = buildPostRequest(commitUrl, body, idToken);
        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        String now = Instant.now().toString();
                        listing.setCreatedAt(now);
                        listing.setUpdatedAt(now);
                        return listing;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "createListing(adoption)", resp.statusCode(), resp.body(),
                            "Could not save adoption listing to Firebase.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    /** Publicly visible listings (status IN ['APPROVED', 'AVAILABLE']) for Adopt a Pet tab. */
    public CompletableFuture<List<AdoptionListing>> fetchAvailableListings(String idToken) {
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in to view available pets."));
        }
        JsonArray inValues = new JsonArray();
        inValues.add(strWrap(AdoptionListing.STATUS_APPROVED));
        inValues.add(strWrap(AdoptionListing.STATUS_AVAILABLE));
        JsonObject arrayVal = new JsonObject();
        arrayVal.add("values", inValues);
        JsonObject val = new JsonObject();
        val.add("arrayValue", arrayVal);

        return queryListings("status", "IN", val, idToken, "Could not load available pets.");
    }

    public CompletableFuture<List<AdoptionListing>> fetchListingsForOwner(String ownerId, String idToken) {
        if (isBlank(ownerId) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in to view your adoption listings."));
        }
        return queryListings("ownerId", "EQUAL", strWrap(ownerId.trim()), idToken,
                "Could not load your adoption listings.");
    }

    public CompletableFuture<List<AdoptionListing>> fetchAllListings(String idToken) {
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in as Admin to load adoption listings."));
        }
        String url;
        try {
            url = FirebaseConfig.getFirestoreCollectionUrl(AdoptionListing.COLLECTION_ADOPTION) + "?pageSize=300";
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
                        List<AdoptionListing> list = new ArrayList<>();
                        if (json != null && json.has("documents") && json.get("documents").isJsonArray()) {
                            for (JsonElement el : json.getAsJsonArray("documents")) {
                                if (el != null && el.isJsonObject()) {
                                    list.add(fromListingDocument(el.getAsJsonObject()));
                                }
                            }
                        }
                        sortListingsNewestFirst(list);
                        return list;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "fetchAllListings(adoption)", resp.statusCode(), resp.body(),
                            "Could not load adoption listings from Firebase.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    public CompletableFuture<Void> updateListingFields(
            String petId, Map<String, Object> fieldValues, String[] serverTsFields, String idToken
    ) {
        return commitUpdate(AdoptionListing.COLLECTION_ADOPTION, petId, fieldValues, serverTsFields, idToken,
                "Could not update adoption listing.");
    }

    public CompletableFuture<Void> updateListingStatus(
            String petId,
            String status,
            String rejectionReason,
            String adminNotes,
            String[] serverTsFields,
            String idToken
    ) {
        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put("status", AdoptionListing.normalizeStatus(status));
        if (rejectionReason != null) updates.put("rejectionReason", rejectionReason);
        if (adminNotes != null) updates.put("adminNotes", adminNotes);
        return commitUpdate(AdoptionListing.COLLECTION_ADOPTION, petId, updates, serverTsFields, idToken,
                "Could not update listing status.");
    }

    public CompletableFuture<Void> deleteListing(String petId, String idToken) {
        if (isBlank(petId) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REQUEST", "Missing listing ID or token."));
        }
        String url;
        try {
            url = FirebaseConfig.getFirestoreDocumentUrl(AdoptionListing.COLLECTION_ADOPTION, petId.trim());
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + idToken)
                .DELETE()
                .build();

        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        FirestoreRequestGuard.getInstance().invalidateScope(AdoptionListing.COLLECTION_ADOPTION);
                        return (Void) null;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "deleteListing(" + petId + ")", resp.statusCode(), resp.body(),
                            "Could not delete adoption listing.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    // ================= ADOPTION REQUESTS (adoption_requests) =================

    public CompletableFuture<AdoptionRequest> createAdoptionRequest(AdoptionRequest request, String idToken) {
        if (request == null || isBlank(request.getRequestId())
                || isBlank(request.getPetId()) || isBlank(request.getApplicantId())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REQUEST", "Missing request ID, pet ID, or applicant UID."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in to submit an adoption request."));
        }

        String docName;
        String commitUrl;
        try {
            docName = buildDocumentResourceName(AdoptionRequest.COLLECTION_ADOPTION_REQUESTS, request.getRequestId());
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        request.setStatus(AdoptionRequest.STATUS_PENDING);
        JsonObject fields = toRequestFields(request);

        JsonObject doc = new JsonObject();
        doc.addProperty("name", docName);
        doc.add("fields", fields);

        JsonObject pre = new JsonObject();
        pre.addProperty("exists", false);

        JsonArray transforms = new JsonArray();
        transforms.add(serverTimestampTransform("createdAt"));
        transforms.add(serverTimestampTransform("updatedAt"));

        JsonObject write = new JsonObject();
        write.add("update", doc);
        write.add("currentDocument", pre);
        write.add("updateTransforms", transforms);

        JsonArray writes = new JsonArray();
        writes.add(write);
        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest req = buildPostRequest(commitUrl, body, idToken);
        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        FirestoreRequestGuard.getInstance().invalidateScope(AdoptionRequest.COLLECTION_ADOPTION_REQUESTS);
                        String now = Instant.now().toString();
                        request.setCreatedAt(now);
                        request.setUpdatedAt(now);
                        return request;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "createAdoptionRequest(adoption_requests)", resp.statusCode(), resp.body(),
                            "Could not save adoption request to Firebase.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    public CompletableFuture<List<AdoptionRequest>> fetchRequestsForApplicant(String applicantId, String idToken) {
        return queryRequests("applicantId", applicantId, idToken, "Could not load your adoption requests.");
    }

    public CompletableFuture<List<AdoptionRequest>> fetchRequestsForOwner(String ownerId, String idToken) {
        return queryRequests("ownerId", ownerId, idToken, "Could not load requests for your listings.");
    }

    public CompletableFuture<List<AdoptionRequest>> fetchRequestsForPet(String petId, String idToken) {
        return queryRequests("petId", petId, idToken, "Could not load requests for this pet.");
    }

    public CompletableFuture<List<AdoptionRequest>> fetchAllRequests(String idToken) {
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in as Admin to load adoption requests."));
        }
        String url;
        try {
            url = FirebaseConfig.getFirestoreCollectionUrl(AdoptionRequest.COLLECTION_ADOPTION_REQUESTS) + "?pageSize=300";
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
                        List<AdoptionRequest> list = new ArrayList<>();
                        if (json != null && json.has("documents") && json.get("documents").isJsonArray()) {
                            for (JsonElement el : json.getAsJsonArray("documents")) {
                                if (el != null && el.isJsonObject()) {
                                    list.add(fromRequestDocument(el.getAsJsonObject()));
                                }
                            }
                        }
                        sortRequestsNewestFirst(list);
                        return list;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "fetchAllRequests(adoption_requests)", resp.statusCode(), resp.body(),
                            "Could not load adoption requests from Firebase.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    public CompletableFuture<Void> updateRequestFields(
            String requestId, Map<String, Object> fieldValues, String[] serverTsFields, String idToken
    ) {
        return commitUpdate(AdoptionRequest.COLLECTION_ADOPTION_REQUESTS, requestId,
                fieldValues, serverTsFields, idToken, "Could not update adoption request.");
    }

    /**
     * Atomically marks an adoption request OWNER_ACCEPTED and sets the pet listing to ADOPTION_PENDING.
     */
    public CompletableFuture<Void> acceptRequestByOwnerAtomic(
            String requestId, String petId, String ownerRemarks, String idToken
    ) {
        if (isBlank(requestId) || isBlank(petId) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REQUEST", "Missing request ID, pet ID, or token."));
        }
        String commitUrl;
        try {
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        Map<String, Object> reqFields = new LinkedHashMap<>();
        reqFields.put("status", AdoptionRequest.STATUS_OWNER_ACCEPTED);
        reqFields.put("ownerRemarks", ownerRemarks == null ? "" : ownerRemarks);

        Map<String, Object> listingFields = new LinkedHashMap<>();
        listingFields.put("status", AdoptionListing.STATUS_ADOPTION_PENDING);

        JsonArray writes = new JsonArray();
        writes.add(buildUpdateWrite(AdoptionRequest.COLLECTION_ADOPTION_REQUESTS, requestId,
                reqFields, new String[]{"reviewedAt"}));
        writes.add(buildUpdateWrite(AdoptionListing.COLLECTION_ADOPTION, petId,
                listingFields, new String[0]));

        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest req = buildPostRequest(commitUrl, body, idToken);
        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) return (Void) null;
                    throw FirestoreUserService.translateHttpError(
                            "acceptRequestByOwnerAtomic", resp.statusCode(), resp.body(),
                            "Could not accept adoption request.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    /**
     * Atomically marks an adoption request COMPLETED and sets the pet listing to ADOPTED with adoptedAt.
     */
    public CompletableFuture<Void> completeAdoptionAtomic(
            String requestId, String petId, String adminNotes, String idToken
    ) {
        if (isBlank(requestId) || isBlank(petId) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REQUEST", "Missing request ID, pet ID, or token."));
        }
        String commitUrl;
        try {
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        Map<String, Object> reqFields = new LinkedHashMap<>();
        reqFields.put("status", AdoptionRequest.STATUS_COMPLETED);
        reqFields.put("adminNotes", adminNotes == null ? "" : adminNotes);

        Map<String, Object> listingFields = new LinkedHashMap<>();
        listingFields.put("status", AdoptionListing.STATUS_ADOPTED);
        listingFields.put("adminNotes", adminNotes == null ? "" : adminNotes);

        JsonArray writes = new JsonArray();
        writes.add(buildUpdateWrite(AdoptionRequest.COLLECTION_ADOPTION_REQUESTS, requestId,
                reqFields, new String[]{"reviewedAt"}));
        writes.add(buildUpdateWrite(AdoptionListing.COLLECTION_ADOPTION, petId,
                listingFields, new String[]{"adoptedAt"}));

        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest req = buildPostRequest(commitUrl, body, idToken);
        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        FirestoreRequestGuard.getInstance().invalidateScope(AdoptionListing.COLLECTION_ADOPTION);
                        FirestoreRequestGuard.getInstance().invalidateScope(AdoptionRequest.COLLECTION_ADOPTION_REQUESTS);
                        return (Void) null;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "completeAdoptionAtomic", resp.statusCode(), resp.body(),
                            "Could not complete adoption.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    // ================= STRUCTURED QUERIES =================

    private CompletableFuture<List<AdoptionListing>> queryListings(
            String fieldPath, String op, JsonObject valueWrap, String idToken, String errMsg
    ) {
        String url;
        try {
            url = buildDocumentsBaseUrl() + ":runQuery";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject body = buildSimpleQuery(AdoptionListing.COLLECTION_ADOPTION, fieldPath, op, valueWrap);
        HttpRequest req = buildPostRequest(url, body, idToken);
        String queryKey = fieldPath + ":" + op + ":" + valueWrap.toString();
        return FirestoreRequestGuard.getInstance()
                .executeQuery(CLIENT, req, AdoptionListing.COLLECTION_ADOPTION, queryKey)
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        List<AdoptionListing> list = new ArrayList<>();
                        JsonElement el = JsonParser.parseString(resp.body());
                        if (el.isJsonArray()) {
                            for (JsonElement item : el.getAsJsonArray()) {
                                if (item.isJsonObject() && item.getAsJsonObject().has("document")) {
                                    list.add(fromListingDocument(item.getAsJsonObject().getAsJsonObject("document")));
                                }
                            }
                        }
                        sortListingsNewestFirst(list);
                        return list;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "queryListings(" + fieldPath + ")", resp.statusCode(), resp.body(), errMsg);
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    private CompletableFuture<List<AdoptionRequest>> queryRequests(
            String fieldPath, String value, String idToken, String errMsg
    ) {
        if (isBlank(value) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in to load adoption requests."));
        }
        String url;
        try {
            url = buildDocumentsBaseUrl() + ":runQuery";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject body = buildSimpleQuery(AdoptionRequest.COLLECTION_ADOPTION_REQUESTS,
                fieldPath, "EQUAL", strWrap(value.trim()));
        HttpRequest req = buildPostRequest(url, body, idToken);
        String queryKey = fieldPath + "=" + value.trim();
        return FirestoreRequestGuard.getInstance()
                .executeQuery(CLIENT, req, AdoptionRequest.COLLECTION_ADOPTION_REQUESTS, queryKey)
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        List<AdoptionRequest> list = new ArrayList<>();
                        JsonElement el = JsonParser.parseString(resp.body());
                        if (el.isJsonArray()) {
                            for (JsonElement item : el.getAsJsonArray()) {
                                if (item.isJsonObject() && item.getAsJsonObject().has("document")) {
                                    list.add(fromRequestDocument(item.getAsJsonObject().getAsJsonObject("document")));
                                }
                            }
                        }
                        sortRequestsNewestFirst(list);
                        return list;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "queryRequests(" + fieldPath + ")", resp.statusCode(), resp.body(), errMsg);
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    private JsonObject buildSimpleQuery(String collection, String fieldPath, String op, JsonObject valueWrap) {
        JsonObject fromCol = new JsonObject();
        fromCol.addProperty("collectionId", collection);
        JsonArray from = new JsonArray();
        from.add(fromCol);

        JsonObject field = new JsonObject();
        field.addProperty("fieldPath", fieldPath);

        JsonObject ff = new JsonObject();
        ff.add("field", field);
        ff.addProperty("op", op);
        ff.add("value", valueWrap);

        JsonObject where = new JsonObject();
        where.add("fieldFilter", ff);

        JsonObject sq = new JsonObject();
        sq.add("from", from);
        sq.add("where", where);

        JsonObject body = new JsonObject();
        body.add("structuredQuery", sq);
        return body;
    }

    // ================= JSON SERIALIZATION (TESTABLE STATIC HELPERS) =================

    public static JsonObject toListingFields(AdoptionListing l, boolean includeNullTimestamps) {
        JsonObject f = new JsonObject();
        putStr(f, "petId", l.getPetId());
        putStr(f, "ownerId", l.getOwnerId());
        putStr(f, "ownerName", l.getOwnerName());
        putStr(f, "petName", l.getPetName());
        putStr(f, "petType", l.getPetType());
        putStr(f, "breed", l.getBreed());
        putStr(f, "age", l.getAge());
        putStr(f, "ageGroup", l.getAgeGroup());
        putInt(f, "ageMonths", l.getAgeMonths());
        putStr(f, "gender", l.getGender());
        putStr(f, "color", l.getColor());
        putStr(f, "weight", l.getWeight());
        putStr(f, "vaccinationStatus", l.getVaccinationStatus());
        putStr(f, "healthCondition", l.getHealthCondition());
        putStr(f, "neuteredSpayed", l.getNeuteredSpayed());
        putStr(f, "personality", l.getPersonality());
        putStr(f, "friendlyWithChildren", l.getFriendlyWithChildren());
        putStr(f, "friendlyWithAnimals", l.getFriendlyWithAnimals());
        putStr(f, "specialCare", l.getSpecialCare());
        putStringArray(f, "images", l.getImages());
        putStr(f, "primaryImageUrl", l.getPrimaryImageUrl());
        putStr(f, "location", l.getLocation());
        putStr(f, "city", l.getCity());
        putStr(f, "contactNumber", l.getContactNumber());
        putStr(f, "preferredContactMethod", l.getPreferredContactMethod());
        putStr(f, "adoptionReason", l.getAdoptionReason());
        putStr(f, "status", l.getStatus());
        putStr(f, "rejectionReason", l.getRejectionReason());
        putStr(f, "adminNotes", l.getAdminNotes());
        if (includeNullTimestamps) {
            putNull(f, "approvedAt");
            putNull(f, "adoptedAt");
        }
        return f;
    }

    public static AdoptionListing fromListingDocument(JsonObject doc) {
        JsonObject f = doc != null && doc.has("fields") && doc.get("fields").isJsonObject()
                ? doc.getAsJsonObject("fields") : new JsonObject();
        String petId = readStr(f, "petId");
        if (isBlank(petId)) {
            petId = extractDocId(doc);
        }
        List<String> images = readStringArray(f, "images");
        String primary = readStr(f, "primaryImageUrl");
        if (isBlank(primary) && !images.isEmpty()) {
            primary = images.get(0);
        }
        return new AdoptionListing(
                petId,
                readStr(f, "ownerId"),
                readStr(f, "ownerName"),
                readStr(f, "petName"),
                readStr(f, "petType"),
                readStr(f, "breed"),
                readStr(f, "age"),
                readStr(f, "ageGroup"),
                readInt(f, "ageMonths"),
                readStr(f, "gender"),
                readStr(f, "color"),
                readStr(f, "weight"),
                readStr(f, "vaccinationStatus"),
                readStr(f, "healthCondition"),
                readStr(f, "neuteredSpayed"),
                readStr(f, "personality"),
                readStr(f, "friendlyWithChildren"),
                readStr(f, "friendlyWithAnimals"),
                readStr(f, "specialCare"),
                images,
                primary,
                readStr(f, "location"),
                readStr(f, "city"),
                readStr(f, "contactNumber"),
                readStr(f, "preferredContactMethod"),
                readStr(f, "adoptionReason"),
                readStr(f, "status"),
                readStr(f, "rejectionReason"),
                readStr(f, "adminNotes"),
                readTs(f, "createdAt"),
                readTs(f, "updatedAt"),
                readTs(f, "approvedAt"),
                readTs(f, "adoptedAt")
        );
    }

    public static JsonObject toRequestFields(AdoptionRequest r) {
        JsonObject f = new JsonObject();
        putStr(f, "requestId", r.getRequestId());
        putStr(f, "petId", r.getPetId());
        // Alias for compatibility with earlier schema placeholders in firestore.rules
        putStr(f, "listingId", r.getPetId());
        putStr(f, "petName", r.getPetName());
        putStr(f, "ownerId", r.getOwnerId());
        putStr(f, "applicantId", r.getApplicantId());
        putStr(f, "userId", r.getApplicantId());
        putStr(f, "applicantName", r.getApplicantName());
        putStr(f, "applicantContact", r.getApplicantContact());
        putStr(f, "applicantEmail", r.getApplicantEmail());
        putStr(f, "applicantAddress", r.getApplicantAddress());
        putStr(f, "city", r.getCity());
        putStr(f, "housingType", r.getHousingType());
        putStr(f, "previousPetExperience", r.getPreviousPetExperience());
        putStr(f, "adoptionReason", r.getAdoptionReason());
        putBool(f, "longTermCare", r.isLongTermCare());
        putBool(f, "homeVerificationReady", r.isHomeVerificationReady());
        putStr(f, "status", r.getStatus());
        putStr(f, "ownerRemarks", r.getOwnerRemarks());
        putStr(f, "adminNotes", r.getAdminNotes());
        putNull(f, "reviewedAt");
        return f;
    }

    public static AdoptionRequest fromRequestDocument(JsonObject doc) {
        JsonObject f = doc != null && doc.has("fields") && doc.get("fields").isJsonObject()
                ? doc.getAsJsonObject("fields") : new JsonObject();
        String requestId = readStr(f, "requestId");
        if (isBlank(requestId)) requestId = extractDocId(doc);
        String petId = readStr(f, "petId");
        if (isBlank(petId)) petId = readStr(f, "listingId");
        String applicantId = readStr(f, "applicantId");
        if (isBlank(applicantId)) applicantId = readStr(f, "userId");
        return new AdoptionRequest(
                requestId,
                petId,
                readStr(f, "petName"),
                readStr(f, "ownerId"),
                applicantId,
                readStr(f, "applicantName"),
                readStr(f, "applicantContact"),
                readStr(f, "applicantEmail"),
                readStr(f, "applicantAddress"),
                readStr(f, "city"),
                readStr(f, "housingType"),
                readStr(f, "previousPetExperience"),
                readStr(f, "adoptionReason"),
                readBool(f, "longTermCare"),
                readBool(f, "homeVerificationReady"),
                readStr(f, "status"),
                readStr(f, "ownerRemarks"),
                readStr(f, "adminNotes"),
                readTs(f, "createdAt"),
                readTs(f, "updatedAt"),
                readTs(f, "reviewedAt")
        );
    }

    // ================= COMMIT / HTTP HELPERS =================

    private CompletableFuture<Void> commitUpdate(
            String collection,
            String docId,
            Map<String, Object> fieldValues,
            String[] serverTsFields,
            String idToken,
            String errorMsg
    ) {
        if (isBlank(docId) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REQUEST", "Missing document ID or token."));
        }
        String commitUrl;
        try {
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonArray writes = new JsonArray();
        writes.add(buildUpdateWrite(collection, docId, fieldValues, serverTsFields));
        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest req = buildPostRequest(commitUrl, body, idToken);
        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) return (Void) null;
                    throw FirestoreUserService.translateHttpError(
                            "update(" + collection + "/" + docId + ")",
                            resp.statusCode(), resp.body(), errorMsg);
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    private JsonObject buildUpdateWrite(
            String collection, String docId, Map<String, Object> fieldValues, String[] serverTsFields
    ) {
        JsonObject fields = new JsonObject();
        JsonArray maskPaths = new JsonArray();
        if (fieldValues != null) {
            for (Map.Entry<String, Object> entry : fieldValues.entrySet()) {
                String k = entry.getKey();
                Object v = entry.getValue();
                if (v == null) {
                    putNull(fields, k);
                } else if (v instanceof Boolean b) {
                    putBool(fields, k, b);
                } else if (v instanceof Integer n) {
                    putInt(fields, k, n);
                } else if (v instanceof List<?> list) {
                    List<String> strList = new ArrayList<>();
                    for (Object item : list) {
                        if (item != null && !item.toString().isBlank()) strList.add(item.toString().trim());
                    }
                    putStringArray(fields, k, strList);
                } else {
                    putStr(fields, k, v.toString());
                }
                maskPaths.add(k);
            }
        }

        JsonObject doc = new JsonObject();
        doc.addProperty("name", buildDocumentResourceName(collection, docId));
        doc.add("fields", fields);

        JsonObject updateMask = new JsonObject();
        updateMask.add("fieldPaths", maskPaths);

        JsonArray transforms = new JsonArray();
        transforms.add(serverTimestampTransform("updatedAt"));
        if (serverTsFields != null) {
            for (String f : serverTsFields) {
                if (!isBlank(f) && !"updatedAt".equals(f)) {
                    transforms.add(serverTimestampTransform(f));
                }
            }
        }

        JsonObject write = new JsonObject();
        write.add("update", doc);
        write.add("updateMask", updateMask);
        write.add("updateTransforms", transforms);
        return write;
    }

    private HttpRequest buildPostRequest(String url, JsonObject body, String idToken) {
        return HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + idToken)
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                .build();
    }

    private static JsonObject serverTimestampTransform(String fieldPath) {
        JsonObject tr = new JsonObject();
        tr.addProperty("fieldPath", fieldPath);
        tr.addProperty("setToServerValue", "REQUEST_TIME");
        return tr;
    }

    private static String buildDocumentsBaseUrl() {
        String projectId = FirebaseConfig.getProjectId();
        if (projectId == null || projectId.isBlank() || projectId.startsWith("YOUR_")) {
            throw new IllegalStateException("Firebase Project ID is not configured.");
        }
        return FirebaseConfig.FIRESTORE_BASE_URL + projectId.trim()
                + "/databases/" + FirebaseConfig.FIRESTORE_DATABASE_ID + "/documents";
    }

    private static String buildDocumentResourceName(String collection, String docId) {
        String projectId = FirebaseConfig.getProjectId();
        if (projectId == null || projectId.isBlank() || projectId.startsWith("YOUR_")) {
            throw new IllegalStateException("Firebase Project ID is not configured.");
        }
        return "projects/" + projectId.trim()
                + "/databases/" + FirebaseConfig.FIRESTORE_DATABASE_ID
                + "/documents/" + collection.trim() + "/" + docId.trim();
    }

    private static JsonObject strWrap(String value) {
        JsonObject wrap = new JsonObject();
        wrap.addProperty("stringValue", value == null ? "" : value.trim());
        return wrap;
    }

    private static void putStr(JsonObject f, String k, String v) {
        f.add(k, strWrap(v));
    }

    private static void putInt(JsonObject f, String k, int v) {
        JsonObject wrap = new JsonObject();
        wrap.addProperty("integerValue", String.valueOf(v));
        f.add(k, wrap);
    }

    private static void putBool(JsonObject f, String k, boolean v) {
        JsonObject wrap = new JsonObject();
        wrap.addProperty("booleanValue", v);
        f.add(k, wrap);
    }

    private static void putNull(JsonObject f, String k) {
        JsonObject wrap = new JsonObject();
        wrap.addProperty("nullValue", "NULL_VALUE");
        f.add(k, wrap);
    }

    private static void putStringArray(JsonObject f, String k, List<String> values) {
        JsonArray arr = new JsonArray();
        if (values != null) {
            for (String v : values) {
                if (!isBlank(v)) {
                    arr.add(strWrap(v));
                }
            }
        }
        JsonObject arrayObj = new JsonObject();
        arrayObj.add("values", arr);
        JsonObject wrap = new JsonObject();
        wrap.add("arrayValue", arrayObj);
        f.add(k, wrap);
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

    private static boolean readBool(JsonObject f, String k) {
        if (f == null || !f.has(k) || !f.get(k).isJsonObject()) return false;
        JsonObject w = f.getAsJsonObject(k);
        return w.has("booleanValue") && w.get("booleanValue").isJsonPrimitive()
                && w.get("booleanValue").getAsBoolean();
    }

    private static List<String> readStringArray(JsonObject f, String k) {
        List<String> out = new ArrayList<>();
        if (f == null || !f.has(k) || !f.get(k).isJsonObject()) return out;
        JsonObject w = f.getAsJsonObject(k);
        if (w.has("arrayValue") && w.get("arrayValue").isJsonObject()) {
            JsonObject av = w.getAsJsonObject("arrayValue");
            if (av.has("values") && av.get("values").isJsonArray()) {
                for (JsonElement el : av.getAsJsonArray("values")) {
                    if (el.isJsonObject() && el.getAsJsonObject().has("stringValue")) {
                        String s = el.getAsJsonObject().get("stringValue").getAsString();
                        if (!isBlank(s)) out.add(s.trim());
                    }
                }
            }
        }
        return out;
    }

    private static String readTs(JsonObject f, String k) {
        if (f == null || !f.has(k) || !f.get(k).isJsonObject()) return "";
        JsonObject w = f.getAsJsonObject(k);
        if (w.has("timestampValue") && w.get("timestampValue").isJsonPrimitive()) {
            return w.get("timestampValue").getAsString();
        }
        return w.has("stringValue") && w.get("stringValue").isJsonPrimitive()
                ? w.get("stringValue").getAsString() : "";
    }

    private static String extractDocId(JsonObject doc) {
        if (doc == null || !doc.has("name") || !doc.get("name").isJsonPrimitive()) return "";
        String name = doc.get("name").getAsString();
        return name.contains("/") ? name.substring(name.lastIndexOf('/') + 1) : name;
    }

    private static void sortListingsNewestFirst(List<AdoptionListing> list) {
        list.sort(Comparator.comparing(
                a -> a.getCreatedAt() == null ? "" : a.getCreatedAt(),
                Comparator.reverseOrder()));
    }

    private static void sortRequestsNewestFirst(List<AdoptionRequest> list) {
        list.sort(Comparator.comparing(
                r -> r.getCreatedAt() == null ? "" : r.getCreatedAt(),
                Comparator.reverseOrder()));
    }

    private ProfileException translateThrowable(Throwable ex) {
        Throwable cause = ex;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof ProfileException pe) return pe;
        if (cause instanceof HttpTimeoutException) {
            return new ProfileException("TIMEOUT", "Request timed out. Please check your internet connection.", cause);
        }
        if (cause instanceof ConnectException || cause instanceof UnknownHostException
                || cause instanceof UnresolvedAddressException || cause instanceof IOException) {
            return new ProfileException("NETWORK_ERROR", "Unable to reach Firebase. Please check your internet connection.", cause);
        }
        return new ProfileException("UNEXPECTED_ERROR", "An unexpected Firebase error occurred.", cause);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
