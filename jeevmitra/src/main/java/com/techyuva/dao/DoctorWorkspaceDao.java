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
import com.techyuva.model.Appointment;
import com.techyuva.model.MedicalRecord;
import com.techyuva.model.UserProfile;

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
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Data Access Object for Veterinarian Dashboard operations across:
 * - appointments (filtered by doctorId == auth.uid)
 * - medical_records (filtered by doctorId == auth.uid)
 * - users/{doctorUid} (permitted profile fields only + Cloudinary avatar)
 */
public class DoctorWorkspaceDao {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final Gson gson = new Gson();
    private final CloudinaryService cloudinaryService = new CloudinaryService();

    // ================= APPOINTMENTS =================

    public CompletableFuture<List<Appointment>> fetchAppointmentsForDoctor(String doctorUid, String idToken) {
        if (isBlank(doctorUid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in as a veterinarian."));
        }
        return runEqualityQuery(Appointment.COLLECTION_APPOINTMENTS, "doctorId", doctorUid, idToken)
                .thenApply(docs -> {
                    List<Appointment> list = new ArrayList<>();
                    for (JsonObject doc : docs) {
                        list.add(AppointmentDao.fromFirestoreDocument(doc));
                    }
                    list.sort(Comparator.comparing(a -> safe(a.getDate()) + " " + safe(a.getTime())));
                    return list;
                });
    }

    public CompletableFuture<Void> updateAppointmentStatusAndNotes(
            String appointmentId, String newStatus, String notes, String idToken
    ) {
        if (isBlank(appointmentId) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_REQUEST", "Missing appointment ID or token."));
        }
        JsonObject fields = new JsonObject();
        putStr(fields, "status", Appointment.normalizeStatus(newStatus));
        List<String> mask = new ArrayList<>();
        mask.add("status");
        if (notes != null) {
            putStr(fields, "notes", notes);
            mask.add("notes");
        }
        return commitUpdate(
                Appointment.COLLECTION_APPOINTMENTS, appointmentId,
                fields, mask.toArray(new String[0]), idToken,
                "updateAppointment(" + appointmentId + ")",
                "Could not update appointment in Firebase.");
    }

    // ================= MEDICAL RECORDS =================

    public CompletableFuture<List<MedicalRecord>> fetchMedicalRecordsForDoctor(String doctorUid, String idToken) {
        if (isBlank(doctorUid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in as a veterinarian."));
        }
        return runEqualityQuery(MedicalRecord.COLLECTION_MEDICAL_RECORDS, "doctorId", doctorUid, idToken)
                .thenApply(docs -> {
                    List<MedicalRecord> list = new ArrayList<>();
                    for (JsonObject doc : docs) {
                        list.add(fromFirestoreRecord(doc));
                    }
                    list.sort(Comparator.comparing(
                            r -> safe(r.getCreatedAt()), Comparator.reverseOrder()));
                    return list;
                });
    }

    public CompletableFuture<MedicalRecord> createMedicalRecord(MedicalRecord rec, String idToken) {
        if (rec == null || isBlank(rec.getRecordId()) || isBlank(rec.getDoctorId())) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_RECORD", "Missing medical record details."));
        }
        if (isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_TOKEN", "Please sign in to save medical records."));
        }
        String docName;
        String commitUrl;
        try {
            docName = buildDocName(MedicalRecord.COLLECTION_MEDICAL_RECORDS, rec.getRecordId());
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fields = recordToFields(rec);
        putStr(fields, "recordId", rec.getRecordId());
        putStr(fields, "doctorId", rec.getDoctorId());
        putStr(fields, "doctorName", rec.getDoctorName());

        JsonObject doc = new JsonObject();
        doc.addProperty("name", docName);
        doc.add("fields", fields);

        JsonObject pre = new JsonObject();
        pre.addProperty("exists", false);

        JsonArray transforms = new JsonArray();
        transforms.add(serverTs("createdAt"));
        transforms.add(serverTs("updatedAt"));

        JsonObject write = new JsonObject();
        write.add("update", doc);
        write.add("currentDocument", pre);
        write.add("updateTransforms", transforms);

        JsonArray writes = new JsonArray();
        writes.add(write);
        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest req = buildPost(commitUrl, body, idToken);
        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        String now = Instant.now().toString();
                        return new MedicalRecord(
                                rec.getRecordId(), rec.getPatientId(), rec.getPatientName(),
                                rec.getAnimalType(), rec.getOwnerId(), rec.getOwnerName(),
                                rec.getDoctorId(), rec.getDoctorName(), rec.getAppointmentId(),
                                rec.getRecordType(), rec.getDiagnosis(), rec.getSymptoms(),
                                rec.getTreatment(), rec.getMedicines(), rec.getVaccination(),
                                rec.getFollowUpDate(), rec.getRemarks(), rec.getStatus(), now, now);
                    }
                    throw FirestoreUserService.translateHttpError(
                            "createMedicalRecord(" + rec.getRecordId() + ")",
                            resp.statusCode(), resp.body(),
                            "Could not save medical record to Firebase.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    public CompletableFuture<Void> updateMedicalRecord(MedicalRecord rec, String idToken) {
        if (rec == null || isBlank(rec.getRecordId()) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("INVALID_RECORD", "Missing medical record ID or token."));
        }
        JsonObject fields = recordToFields(rec);
        String[] paths = {
                "patientId", "patientName", "animalType", "ownerId", "ownerName",
                "appointmentId", "recordType", "diagnosis", "symptoms", "treatment",
                "medicines", "vaccination", "followUpDate", "remarks", "status"
        };
        return commitUpdate(
                MedicalRecord.COLLECTION_MEDICAL_RECORDS, rec.getRecordId(),
                fields, paths, idToken,
                "updateMedicalRecord(" + rec.getRecordId() + ")",
                "Could not update medical record in Firebase.");
    }

    // ================= DOCTOR PROFILE =================

    public CompletableFuture<String> uploadDoctorPhoto(File imageFile) {
        return cloudinaryService.uploadImage(imageFile, "profile_images");
    }

    public CompletableFuture<UserProfile> updateDoctorProfile(
            String uid,
            String fullName,
            String mobileNumber,
            String address,
            String qualification,
            String specialization,
            String experience,
            String clinicName,
            String profileImageUrl,
            String idToken
    ) {
        if (isBlank(uid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in to update your profile."));
        }
        JsonObject fields = new JsonObject();
        List<String> mask = new ArrayList<>();
        addMasked(fields, mask, "fullName", fullName);
        addMasked(fields, mask, "mobileNumber", mobileNumber);
        addMasked(fields, mask, "address", address);
        addMasked(fields, mask, "qualification", qualification);
        addMasked(fields, mask, "specialization", specialization);
        addMasked(fields, mask, "experience", experience);
        addMasked(fields, mask, "clinicName", clinicName);
        if (profileImageUrl != null && !profileImageUrl.isBlank()) {
            addMasked(fields, mask, "profileImageUrl", profileImageUrl);
        }

        StringBuilder q = new StringBuilder("?");
        for (int i = 0; i < mask.size(); i++) {
            if (i > 0) q.append("&");
            q.append("updateMask.fieldPaths=").append(mask.get(i));
        }

        String url;
        try {
            url = FirebaseConfig.getFirestoreDocumentUrl(UserProfile.COLLECTION_USERS, uid) + q;
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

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
                        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(resp.body());
                        return FirestoreUserService.fromFirestoreDocument(uid, json);
                    }
                    throw FirestoreUserService.translateHttpError(
                            "updateDoctorProfile(" + uid + ")",
                            resp.statusCode(), resp.body(),
                            "Could not update veterinarian profile.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    // ================= HELPERS =================

    private CompletableFuture<List<JsonObject>> runEqualityQuery(
            String collection, String fieldPath, String value, String idToken
    ) {
        String url;
        try {
            url = buildDocumentsBaseUrl() + ":runQuery";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fromCol = new JsonObject();
        fromCol.addProperty("collectionId", collection);
        JsonArray from = new JsonArray();
        from.add(fromCol);

        JsonObject field = new JsonObject();
        field.addProperty("fieldPath", fieldPath);
        JsonObject val = new JsonObject();
        val.addProperty("stringValue", value.trim());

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
        return FirestoreRequestGuard.getInstance()
                .executeQuery(CLIENT, req, collection, fieldPath + "=" + value.trim())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        List<JsonObject> docs = new ArrayList<>();
                        JsonElement el = JsonParser.parseString(resp.body());
                        if (el.isJsonArray()) {
                            for (JsonElement item : el.getAsJsonArray()) {
                                if (item.isJsonObject() && item.getAsJsonObject().has("document")) {
                                    docs.add(item.getAsJsonObject().getAsJsonObject("document"));
                                }
                            }
                        }
                        return docs;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "query(" + collection + ")", resp.statusCode(), resp.body(),
                            "Could not load data from " + collection + ".");
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    private CompletableFuture<Void> commitUpdate(
            String collection, String docId, JsonObject fields, String[] maskPaths,
            String idToken, String op, String fallbackErr
    ) {
        String docName;
        String commitUrl;
        try {
            docName = buildDocName(collection, docId);
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject doc = new JsonObject();
        doc.addProperty("name", docName);
        doc.add("fields", fields);

        JsonArray mp = new JsonArray();
        for (String p : maskPaths) mp.add(p);
        JsonObject mask = new JsonObject();
        mask.add("fieldPaths", mp);

        JsonArray tr = new JsonArray();
        tr.add(serverTs("updatedAt"));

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
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        FirestoreRequestGuard.getInstance().invalidateScope(collection);
                        return (Void) null;
                    }
                    throw FirestoreUserService.translateHttpError(op, resp.statusCode(), resp.body(), fallbackErr);
                })
                .exceptionally(ex -> { throw translateThrowable(ex); });
    }

    private static JsonObject recordToFields(MedicalRecord rec) {
        JsonObject f = new JsonObject();
        putStr(f, "patientId", rec.getPatientId());
        putStr(f, "patientName", rec.getPatientName());
        putStr(f, "animalType", rec.getAnimalType());
        putStr(f, "ownerId", rec.getOwnerId());
        putStr(f, "ownerName", rec.getOwnerName());
        putStr(f, "appointmentId", rec.getAppointmentId());
        putStr(f, "recordType", rec.getRecordType());
        putStr(f, "diagnosis", rec.getDiagnosis());
        putStr(f, "symptoms", rec.getSymptoms());
        putStr(f, "treatment", rec.getTreatment());
        putStr(f, "medicines", rec.getMedicines());
        putStr(f, "vaccination", rec.getVaccination());
        putStr(f, "followUpDate", rec.getFollowUpDate());
        putStr(f, "remarks", rec.getRemarks());
        putStr(f, "status", rec.getStatus());
        return f;
    }

    public static MedicalRecord fromFirestoreRecord(JsonObject doc) {
        JsonObject f = doc != null && doc.has("fields") && doc.get("fields").isJsonObject()
                ? doc.getAsJsonObject("fields") : new JsonObject();
        String id = readStr(f, "recordId");
        if (isBlank(id) && doc != null && doc.has("name")) {
            String n = doc.get("name").getAsString();
            id = n.contains("/") ? n.substring(n.lastIndexOf('/') + 1) : n;
        }
        return new MedicalRecord(
                id,
                readStr(f, "patientId"),
                readStr(f, "patientName"),
                readStr(f, "animalType"),
                readStr(f, "ownerId"),
                readStr(f, "ownerName"),
                readStr(f, "doctorId"),
                readStr(f, "doctorName"),
                readStr(f, "appointmentId"),
                readStr(f, "recordType"),
                readStr(f, "diagnosis"),
                readStr(f, "symptoms"),
                readStr(f, "treatment"),
                readStr(f, "medicines"),
                readStr(f, "vaccination"),
                readStr(f, "followUpDate"),
                readStr(f, "remarks"),
                readStr(f, "status"),
                readTs(f, "createdAt"),
                readTs(f, "updatedAt")
        );
    }

    private HttpRequest buildPost(String url, JsonObject body, String idToken) {
        return HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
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

    private static void addMasked(JsonObject f, List<String> mask, String k, String v) {
        putStr(f, k, v);
        mask.add(k);
    }

    private static void putStr(JsonObject f, String k, String v) {
        JsonObject w = new JsonObject();
        w.addProperty("stringValue", v == null ? "" : v.trim());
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

    private static String buildDocName(String col, String id) {
        String p = FirebaseConfig.getProjectId();
        if (isBlank(p) || p.startsWith("YOUR_")) throw new IllegalStateException("Firebase Project ID is missing.");
        return "projects/" + p.trim() + "/databases/" + FirebaseConfig.FIRESTORE_DATABASE_ID
                + "/documents/" + col + "/" + id.trim();
    }

    private ProfileException translateThrowable(Throwable ex) {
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

    private static String safe(String s) { return s == null ? "" : s; }
    private static boolean isBlank(String s) { return s == null || s.isBlank(); }
}
