package com.techyuva.dao;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.FirestoreUserService.ProfileException;
import com.techyuva.config.FirebaseConfig;
import com.techyuva.model.FeedingReminder;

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
 * DAO for user-private feeding reminders in Cloud Firestore:
 * feeding_reminders/{reminderId}.
 */
public class FeedingReminderDao {

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final Gson gson = new Gson();

    public CompletableFuture<FeedingReminder> createReminder(FeedingReminder r, String idToken) {
        if (r == null || isBlank(r.getReminderId()) || isBlank(r.getUserId())) {
            return CompletableFuture.failedFuture(new ProfileException("INVALID", "Missing reminder details."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(new ProfileException("MISSING_TOKEN", "Please sign in first."));
        }
        String docName;
        String commitUrl;
        try {
            docName = buildDocName(r.getReminderId());
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fields = new JsonObject();
        putStr(fields, "reminderId", r.getReminderId());
        putStr(fields, "userId", r.getUserId());
        putStr(fields, "petName", r.getPetName());
        putStr(fields, "animalType", r.getAnimalType());
        putStr(fields, "feedingDate", r.getFeedingDate());
        putStr(fields, "feedingTime", r.getFeedingTime());
        putStr(fields, "foodType", r.getFoodType());
        putStr(fields, "foodQuantity", r.getFoodQuantity());
        putStr(fields, "specialInstructions", r.getSpecialInstructions());
        putStr(fields, "photoPath", r.getPhotoPath());
        putStr(fields, "status", FeedingReminder.STATUS_PENDING);
        putNull(fields, "completedAt");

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
                        return new FeedingReminder(
                                r.getReminderId(), r.getUserId(), r.getPetName(), r.getAnimalType(),
                                r.getFeedingDate(), r.getFeedingTime(), r.getFoodType(), r.getFoodQuantity(),
                                r.getSpecialInstructions(), FeedingReminder.STATUS_PENDING, r.getPhotoPath(),
                                now, now, "");
                    }
                    throw FirestoreUserService.translateHttpError(
                            "createReminder", resp.statusCode(), resp.body(),
                            "Could not save feeding reminder to Firebase.");
                })
                .exceptionally(ex -> { throw translate(ex); });
    }

    public CompletableFuture<List<FeedingReminder>> fetchRemindersForUser(String userId, String idToken) {
        if (isBlank(userId) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(new ProfileException("MISSING_AUTH", "Please sign in first."));
        }
        String url;
        try {
            url = buildDocumentsBaseUrl() + ":runQuery";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fromCol = new JsonObject();
        fromCol.addProperty("collectionId", FeedingReminder.COLLECTION_FEEDING_REMINDERS);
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
                        List<FeedingReminder> list = new ArrayList<>();
                        JsonElement el = JsonParser.parseString(resp.body());
                        if (el.isJsonArray()) {
                            for (JsonElement item : el.getAsJsonArray()) {
                                if (item.isJsonObject() && item.getAsJsonObject().has("document")) {
                                    list.add(fromDoc(item.getAsJsonObject().getAsJsonObject("document")));
                                }
                            }
                        }
                        list.sort(Comparator.comparing(r -> r.getFeedingDate() + " " + r.getFeedingTime()));
                        return list;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "fetchRemindersForUser", resp.statusCode(), resp.body(),
                            "Could not load feeding reminders.");
                })
                .exceptionally(ex -> { throw translate(ex); });
    }

    public CompletableFuture<Void> markAsFed(String reminderId, String idToken) {
        if (isBlank(reminderId) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(new ProfileException("INVALID", "Missing reminder ID."));
        }
        String docName;
        String commitUrl;
        try {
            docName = buildDocName(reminderId);
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fields = new JsonObject();
        putStr(fields, "status", FeedingReminder.STATUS_COMPLETED);

        JsonObject doc = new JsonObject();
        doc.addProperty("name", docName);
        doc.add("fields", fields);

        JsonArray mp = new JsonArray();
        mp.add("status");
        JsonObject mask = new JsonObject();
        mask.add("fieldPaths", mp);

        JsonArray tr = new JsonArray();
        tr.add(serverTs("updatedAt"));
        tr.add(serverTs("completedAt"));

        JsonObject write = new JsonObject();
        write.add("update", doc);
        write.add("updateMask", mask);
        write.add("updateTransforms", tr);

        JsonArray writes = new JsonArray();
        writes.add(write);
        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest req = buildPost(commitUrl, body, idToken);
        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) return (Void) null;
                    throw FirestoreUserService.translateHttpError(
                            "markAsFed", resp.statusCode(), resp.body(),
                            "Could not mark reminder as fed.");
                })
                .exceptionally(ex -> { throw translate(ex); });
    }

    public static FeedingReminder fromDoc(JsonObject doc) {
        JsonObject f = doc != null && doc.has("fields") && doc.get("fields").isJsonObject()
                ? doc.getAsJsonObject("fields") : new JsonObject();
        String id = readStr(f, "reminderId");
        if (isBlank(id) && doc != null && doc.has("name")) {
            String n = doc.get("name").getAsString();
            id = n.contains("/") ? n.substring(n.lastIndexOf('/') + 1) : n;
        }
        return new FeedingReminder(
                id, readStr(f, "userId"), readStr(f, "petName"), readStr(f, "animalType"),
                readStr(f, "feedingDate"), readStr(f, "feedingTime"), readStr(f, "foodType"),
                readStr(f, "foodQuantity"), readStr(f, "specialInstructions"), readStr(f, "status"),
                readStr(f, "photoPath"), readTs(f, "createdAt"), readTs(f, "updatedAt"), readTs(f, "completedAt"));
    }

    private HttpRequest buildPost(String url, JsonObject body, String idToken) {
        return HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + idToken)
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                .build();
    }

    private static JsonObject serverTs(String field) {
        JsonObject tr = new JsonObject();
        tr.addProperty("fieldPath", field);
        tr.addProperty("setToServerValue", "REQUEST_TIME");
        return tr;
    }

    private static void putStr(JsonObject f, String k, String v) {
        JsonObject w = new JsonObject();
        w.addProperty("stringValue", v == null ? "" : v.trim());
        f.add(k, w);
    }

    private static void putNull(JsonObject f, String k) {
        JsonObject w = new JsonObject();
        w.addProperty("nullValue", "NULL_VALUE");
        f.add(k, w);
    }

    private static String readStr(JsonObject f, String k) {
        if (f == null || !f.has(k) || !f.get(k).isJsonObject()) return "";
        JsonObject w = f.getAsJsonObject(k);
        return w.has("stringValue") && w.get("stringValue").isJsonPrimitive()
                ? w.get("stringValue").getAsString() : "";
    }

    private static String readTs(JsonObject f, String k) {
        if (f == null || !f.has(k) || !f.get(k).isJsonObject()) return "";
        JsonObject w = f.getAsJsonObject(k);
        if (w.has("nullValue")) return "";
        if (w.has("timestampValue") && w.get("timestampValue").isJsonPrimitive()) {
            return w.get("timestampValue").getAsString();
        }
        return w.has("stringValue") && w.get("stringValue").isJsonPrimitive()
                ? w.get("stringValue").getAsString() : "";
    }

    private static String buildDocumentsBaseUrl() {
        String p = FirebaseConfig.getProjectId();
        if (isBlank(p) || p.startsWith("YOUR_")) throw new IllegalStateException("Firebase Project ID is missing.");
        return FirebaseConfig.FIRESTORE_BASE_URL + p.trim()
                + "/databases/" + FirebaseConfig.FIRESTORE_DATABASE_ID + "/documents";
    }

    private static String buildDocName(String id) {
        String p = FirebaseConfig.getProjectId();
        if (isBlank(p) || p.startsWith("YOUR_")) throw new IllegalStateException("Firebase Project ID is missing.");
        return "projects/" + p.trim() + "/databases/" + FirebaseConfig.FIRESTORE_DATABASE_ID
                + "/documents/" + FeedingReminder.COLLECTION_FEEDING_REMINDERS + "/" + id.trim();
    }

    private ProfileException translate(Throwable ex) {
        Throwable c = ex;
        while (c instanceof CompletionException && c.getCause() != null) c = c.getCause();
        if (c instanceof ProfileException pe) return pe;
        if (c instanceof HttpTimeoutException) return new ProfileException("TIMEOUT", "Request timed out.", c);
        if (c instanceof ConnectException || c instanceof UnknownHostException
                || c instanceof UnresolvedAddressException || c instanceof IOException) {
            return new ProfileException("NETWORK_ERROR", "Unable to reach Firebase. Check your internet connection.", c);
        }
        return new ProfileException("UNEXPECTED_ERROR", "Unexpected Firebase error.", c);
    }

    private static boolean isBlank(String s) { return s == null || s.isBlank(); }
}
