package com.techyuva.dao;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.FirestoreUserService.ProfileException;
import com.techyuva.config.FirebaseConfig;
import com.techyuva.model.PetRecord;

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
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * DAO for user-owned pets in Cloud Firestore:
 * pets/{petId}.
 * Follows the exact same REST pattern as FeedingReminderDao.
 * Never logs ID tokens, API keys, or secrets.
 */
public class PetDao {

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final Gson gson = new Gson();

    public CompletableFuture<PetRecord> createPet(PetRecord pet, String idToken) {
        if (pet == null || isBlank(pet.getPetId()) || isBlank(pet.getUserId()) || isBlank(pet.getPetName())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID", "Missing required pet details."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in before adding a pet."));
        }

        String docName;
        String commitUrl;
        try {
            docName = buildDocName(pet.getPetId());
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fields = new JsonObject();
        putStr(fields, "petId", pet.getPetId());
        putStr(fields, "userId", pet.getUserId());
        putStr(fields, "petName", pet.getPetName());
        putStr(fields, "breed", pet.getBreed());
        putStr(fields, "age", pet.getAge());
        putStr(fields, "nextVaccinationDate", pet.getNextVaccinationDate());
        putStr(fields, "photoPath", pet.getPhotoPath());

        JsonObject doc = new JsonObject();
        doc.addProperty("name", docName);
        doc.add("fields", fields);

        JsonObject pre = new JsonObject();
        pre.addProperty("exists", false);

        JsonArray tr = new JsonArray();
        tr.add(serverTs("createdAt"));
        tr.add(serverTs("updatedAt"));

        JsonObject write = new JsonObject();
        write.add("update", doc);
        write.add("currentDocument", pre);
        write.add("updateTransforms", tr);

        JsonArray writes = new JsonArray();
        writes.add(write);
        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest req = buildPost(commitUrl, body, idToken);
        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        String now = Instant.now().toString();
                        return new PetRecord(
                                pet.getPetId(),
                                pet.getUserId(),
                                pet.getPetName(),
                                pet.getBreed(),
                                pet.getAge(),
                                pet.getNextVaccinationDate(),
                                pet.getPhotoPath(),
                                now,
                                now
                        );
                    }
                    throw FirestoreUserService.translateHttpError(
                            "createPet", resp.statusCode(), resp.body(),
                            "Could not save pet record to Firebase Firestore.");
                })
                .exceptionally(ex -> { throw translate(ex); });
    }

    public CompletableFuture<List<PetRecord>> fetchPetsForUser(String userId, String idToken) {
        if (isBlank(userId) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in first."));
        }

        String url;
        try {
            url = buildDocumentsBaseUrl() + ":runQuery";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(
                    new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fromCol = new JsonObject();
        fromCol.addProperty("collectionId", PetRecord.COLLECTION_PETS);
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

        HttpRequest req = buildPost(url, body, idToken);
        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        List<PetRecord> list = new ArrayList<>();
                        JsonElement el = JsonParser.parseString(resp.body());
                        if (el.isJsonArray()) {
                            for (JsonElement item : el.getAsJsonArray()) {
                                if (item.isJsonObject() && item.getAsJsonObject().has("document")) {
                                    list.add(fromDoc(item.getAsJsonObject().getAsJsonObject("document")));
                                }
                            }
                        }
                        list.sort(Comparator.comparing(PetRecord::getCreatedAt).reversed());
                        return list;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "fetchPetsForUser", resp.statusCode(), resp.body(),
                            "Could not load pets from Firebase Firestore.");
                })
                .exceptionally(ex -> { throw translate(ex); });
    }

    private PetRecord fromDoc(JsonObject doc) {
        JsonObject f = doc.has("fields") && doc.get("fields").isJsonObject()
                ? doc.getAsJsonObject("fields") : new JsonObject();
        String name = doc.has("name") ? doc.get("name").getAsString() : "";
        String fallbackId = name.contains("/") ? name.substring(name.lastIndexOf('/') + 1) : "";
        return new PetRecord(
                orDefault(str(f, "petId"), fallbackId),
                str(f, "userId"),
                str(f, "petName"),
                str(f, "breed"),
                str(f, "age"),
                str(f, "nextVaccinationDate"),
                str(f, "photoPath"),
                ts(f, "createdAt"),
                ts(f, "updatedAt")
        );
    }

    private HttpRequest buildPost(String url, JsonObject body, String idToken) {
        return HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + idToken)
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                .build();
    }

    private static String buildDocumentsBaseUrl() {
        return "https://firestore.googleapis.com/v1/projects/"
                + FirebaseConfig.getProjectId()
                + "/databases/(default)/documents";
    }

    private static String buildDocName(String petId) {
        return "projects/" + FirebaseConfig.getProjectId()
                + "/databases/(default)/documents/"
                + PetRecord.COLLECTION_PETS + "/" + petId.trim();
    }

    private static JsonObject serverTs(String fieldPath) {
        JsonObject o = new JsonObject();
        o.addProperty("fieldPath", fieldPath);
        o.addProperty("setToServerValue", "REQUEST_TIME");
        return o;
    }

    private static void putStr(JsonObject f, String k, String v) {
        JsonObject o = new JsonObject();
        o.addProperty("stringValue", v == null ? "" : v.trim());
        f.add(k, o);
    }

    private static String str(JsonObject f, String k) {
        if (!f.has(k) || !f.get(k).isJsonObject()) return "";
        JsonObject o = f.getAsJsonObject(k);
        return o.has("stringValue") ? o.get("stringValue").getAsString() : "";
    }

    private static String ts(JsonObject f, String k) {
        if (!f.has(k) || !f.get(k).isJsonObject()) return "";
        JsonObject o = f.getAsJsonObject(k);
        if (o.has("timestampValue")) return o.get("timestampValue").getAsString();
        return o.has("stringValue") ? o.get("stringValue").getAsString() : "";
    }

    private static RuntimeException translate(Throwable ex) {
        Throwable c = ex instanceof CompletionException && ex.getCause() != null ? ex.getCause() : ex;
        if (c instanceof ProfileException pe) return pe;
        if (c instanceof UnknownHostException || c instanceof UnresolvedAddressException
                || c instanceof ConnectException || c instanceof HttpTimeoutException) {
            return new ProfileException("NETWORK",
                    "Unable to reach Firebase. Please check your internet connection.", c);
        }
        if (c instanceof IOException) {
            return new ProfileException("IO_ERROR",
                    "Network error while communicating with Firebase.", c);
        }
        return new ProfileException("UNKNOWN",
                c.getMessage() == null ? "Unexpected pet database error." : c.getMessage(), c);
    }

    private static String orDefault(String v, String fallback) {
        return isBlank(v) ? fallback : v;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
