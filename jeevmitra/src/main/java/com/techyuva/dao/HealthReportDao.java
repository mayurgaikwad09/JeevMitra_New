package com.techyuva.dao;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.techyuva.Services.CloudinaryService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.FirestoreUserService.ProfileException;
import com.techyuva.Services.GeminiAIService;
import com.techyuva.config.AiConfig;
import com.techyuva.config.FirebaseConfig;
import com.techyuva.config.GeminiConfig;
import com.techyuva.model.HealthReport;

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
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * DAO for real AI vision-based pet health analysis (Google Gemini / OpenAI Vision)
 * and Firestore persistence in collection: medical_reports.
 *
 * Strictly forbids fabricated/hardcoded AI responses. Never logs API keys.
 */
public class HealthReportDao {

    public static final String CLOUDINARY_SUBFOLDER = "health_scans";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(12);
    private static final Duration AI_REQUEST_TIMEOUT = Duration.ofSeconds(60);
    private static final Duration FIRESTORE_TIMEOUT = Duration.ofSeconds(20);

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    private final Gson gson = new Gson();
    private final CloudinaryService cloudinaryService;
    private final GeminiAIService geminiAIService;

    public HealthReportDao() {
        this(new CloudinaryService(), new GeminiAIService());
    }

    public HealthReportDao(CloudinaryService cloudinaryService) {
        this(cloudinaryService, new GeminiAIService());
    }

    public HealthReportDao(CloudinaryService cloudinaryService, GeminiAIService geminiAIService) {
        this.cloudinaryService = cloudinaryService != null ? cloudinaryService : new CloudinaryService();
        this.geminiAIService = geminiAIService != null ? geminiAIService : new GeminiAIService();
    }

    // ================= REAL AI VISION ANALYSIS =================

    public CompletableFuture<HealthReport> analyzePetHealth(
            File imageFile,
            String petName,
            String animalType,
            String breed,
            String ageDisplay,
            String symptoms
    ) {
        if (!AiConfig.isConfigured()) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException(AiConfig.buildMissingConfigMessage()));
        }

        final String provider = AiConfig.getProvider();
        final String model = AiConfig.getModel();
        final String prompt = buildPrompt(petName, animalType, breed, ageDisplay, symptoms);

        CompletableFuture<String> rawTextFuture;
        if (AiConfig.PROVIDER_GEMINI.equals(provider)) {
            // Delegate Gemini calls directly to dedicated GeminiAIService (background thread, zero duplication).
            rawTextFuture = geminiAIService.generateAssessmentJson(prompt, imageFile);
        } else {
            final String apiKey;
            try {
                apiKey = AiConfig.getApiKey();
            } catch (IllegalStateException ex) {
                return CompletableFuture.failedFuture(ex);
            }
            rawTextFuture = CompletableFuture.supplyAsync(() -> {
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
                        throw new RuntimeException("Could not read the selected image file.", ex);
                    }
                }
                JsonObject body = buildOpenAiRequestBody(model, prompt, mimeType, base64Image);
                return HttpRequest.newBuilder()
                        .uri(URI.create(AiConfig.OPENAI_CHAT_URL))
                        .timeout(AI_REQUEST_TIMEOUT)
                        .header("Content-Type", "application/json")
                        .header("Authorization", "Bearer " + apiKey)
                        .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                        .build();
            }).thenCompose(req -> CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString()))
                    .thenApply(resp -> {
                        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                            throw translateAiHttpError(provider, resp.statusCode(), resp.body());
                        }
                        return extractOpenAiText(resp.body());
                    });
        }

        return rawTextFuture.thenApply(rawModelText -> {
                    HealthReport report = parseAiJsonResponse(rawModelText);
                    report.setReportId(HealthReport.generateReportId());
                    report.setPetName(petName);
                    report.setAnimalType(animalType);
                    report.setBreed(breed);
                    report.setAge(ageDisplay);
                    report.setReportedSymptoms(symptoms == null ? "" : symptoms);
                    report.setAiProvider(provider + " / " + model);
                    report.setCreatedAt(Instant.now().toString());
                    return report;
                })
                .exceptionally(ex -> { throw translateThrowable(ex, "AI vision service"); });
    }

    public static String buildPrompt(
            String petName, String animalType, String breed, String ageDisplay, String symptoms
    ) {
        String symText = (symptoms == null || symptoms.isBlank()) ? "None reported by owner." : symptoms.trim();
        String breedText = (breed == null || breed.isBlank()) ? "Not specified" : breed.trim();
        return "You are a cautious veterinary triage assistant providing a PRELIMINARY assessment only.\n"
                + "Analyze the provided pet image (if attached) AND the owner's details/symptoms together.\n\n"
                + "PET DETAILS:\n"
                + "- Pet Name: " + petName + "\n"
                + "- Animal Type: " + animalType + "\n"
                + "- Breed: " + breedText + "\n"
                + "- Age: " + ageDisplay + "\n"
                + "- Owner-Reported Symptoms: " + symText + "\n\n"
                + "STRICT SAFETY RULES:\n"
                + "1. NEVER claim a confirmed disease or diagnosis.\n"
                + "2. NEVER prescribe medicines, dosages, or recommend human medicines.\n"
                + "3. Clearly distinguish VISIBLE OBSERVATIONS (only what is reasonably visible in the photo — e.g., skin irritation, hair loss, unusual coat, wounds, eye discharge/redness, swelling) from owner-reported symptoms.\n"
                + "4. If image quality is poor, blurry, missing, or not clearly showing the animal, state that explicitly and use riskLevel \"INSUFFICIENT_INFORMATION\" if you cannot assess safely.\n"
                + "5. For severe/emergency signs (trouble breathing, heavy bleeding, seizures, collapse, suspected poisoning, unconsciousness), set riskLevel to \"EMERGENCY\" and advise immediate veterinary care.\n\n"
                + "Return ONLY a valid JSON object with these exact string/boolean keys:\n"
                + "{\n"
                + "  \"primaryAssessment\": \"2-3 sentence preliminary summary\",\n"
                + "  \"generalObservation\": \"overall visual/general condition observation\",\n"
                + "  \"assessmentStatus\": \"short label e.g. Needs Monitoring / Vet Check Advised / Urgent / Insufficient Info\",\n"
                + "  \"visibleObservations\": \"bullet list of observations strictly visible in the photo (or state if no photo/unclear)\",\n"
                + "  \"possibleExplanations\": \"non-diagnostic possible explanations for the symptoms/observations\",\n"
                + "  \"requiresVetAttention\": true,\n"
                + "  \"warningSigns\": \"key emergency warning signs to watch for\",\n"
                + "  \"riskLevel\": \"LOW | MODERATE | HIGH | EMERGENCY | INSUFFICIENT_INFORMATION\",\n"
                + "  \"riskExplanation\": \"short reason for the assigned risk level\",\n"
                + "  \"recommendations\": \"practical general care, hygiene, food/water guidance, monitoring tips, and when to contact a vet\"\n"
                + "}";
    }

    public static JsonObject buildGeminiRequestBody(String prompt, String mimeType, String base64Image) {
        return GeminiAIService.buildRequestBody(prompt, mimeType, base64Image);
    }

    public static JsonObject buildOpenAiRequestBody(String model, String prompt, String mimeType, String base64Image) {
        JsonArray userContent = new JsonArray();
        JsonObject textPart = new JsonObject();
        textPart.addProperty("type", "text");
        textPart.addProperty("text", prompt);
        userContent.add(textPart);

        if (base64Image != null && !base64Image.isBlank()) {
            JsonObject imgUrl = new JsonObject();
            imgUrl.addProperty("url", "data:" + (mimeType == null ? "image/jpeg" : mimeType) + ";base64," + base64Image);
            JsonObject imgPart = new JsonObject();
            imgPart.addProperty("type", "image_url");
            imgPart.add("image_url", imgUrl);
            userContent.add(imgPart);
        }

        JsonObject userMsg = new JsonObject();
        userMsg.addProperty("role", "user");
        userMsg.add("content", userContent);
        JsonArray messages = new JsonArray();
        messages.add(userMsg);

        JsonObject format = new JsonObject();
        format.addProperty("type", "json_object");

        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.add("messages", messages);
        body.add("response_format", format);
        body.addProperty("temperature", 0.2);
        return body;
    }

    public static String extractGeminiText(String responseBody) {
        return GeminiAIService.extractText(responseBody);
    }

    public static String extractOpenAiText(String responseBody) {
        JsonObject root = FirebaseAuthService.parseJsonObjectSafely(responseBody);
        if (root == null || !root.has("choices") || !root.get("choices").isJsonArray()) {
            throw new IllegalStateException("OpenAI returned an unexpected response format (no choices).");
        }
        JsonArray choices = root.getAsJsonArray("choices");
        if (choices.isEmpty()) {
            throw new IllegalStateException("OpenAI returned an empty analysis result.");
        }
        JsonObject msg = choices.get(0).getAsJsonObject().getAsJsonObject("message");
        if (msg == null || !msg.has("content")) {
            throw new IllegalStateException("OpenAI returned no message content.");
        }
        return msg.get("content").getAsString();
    }

    public static HealthReport parseAiJsonResponse(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            throw new IllegalStateException("AI response was empty.");
        }
        String cleaned = stripMarkdownFences(rawText.trim());
        JsonObject json;
        try {
            json = JsonParser.parseString(cleaned).getAsJsonObject();
        } catch (Exception ex) {
            throw new IllegalStateException("AI returned invalid JSON that could not be parsed safely.", ex);
        }

        String primary = readPlainStr(json, "primaryAssessment");
        String riskLevel = HealthReport.normalizeRiskLevel(readPlainStr(json, "riskLevel"));
        if (primary.isBlank()) {
            throw new IllegalStateException("AI response was missing the primary health assessment summary.");
        }

        HealthReport r = new HealthReport();
        r.setPrimaryAssessment(primary);
        r.setGeneralObservation(readPlainStr(json, "generalObservation"));
        r.setAssessmentStatus(readPlainStr(json, "assessmentStatus"));
        r.setVisibleObservations(readPlainStrOrList(json, "visibleObservations"));
        r.setPossibleExplanations(readPlainStrOrList(json, "possibleExplanations"));
        r.setRequiresVetAttention(json.has("requiresVetAttention") && json.get("requiresVetAttention").isJsonPrimitive()
                && json.get("requiresVetAttention").getAsBoolean());
        r.setWarningSigns(readPlainStrOrList(json, "warningSigns"));
        r.setRiskLevel(riskLevel);
        r.setRiskExplanation(readPlainStr(json, "riskExplanation"));
        r.setRecommendations(readPlainStrOrList(json, "recommendations"));
        return r;
    }

    private static RuntimeException translateAiHttpError(String provider, int code, String body) {
        String detail = "";
        JsonObject json = FirebaseAuthService.parseJsonObjectSafely(body);
        if (json != null && json.has("error") && json.get("error").isJsonObject()) {
            JsonObject err = json.getAsJsonObject("error");
            if (err.has("message") && err.get("message").isJsonPrimitive()) {
                detail = err.get("message").getAsString();
            }
        }
        if (code == 400) {
            return new IllegalStateException("AI API rejected the request (" + provider + " HTTP 400). "
                    + "Please check your API key validity and selected model (" + AiConfig.getModel() + ")."
                    + (detail.isBlank() ? "" : "\nDetails: " + detail));
        }
        if (code == 401 || code == 403) {
            return new IllegalStateException("AI API authentication failed (" + provider + " HTTP " + code
                    + "). Please verify your API key in ai.properties or environment variables."
                    + (detail.isBlank() ? "" : "\nDetails: " + detail));
        }
        if (code == 404) {
            return new IllegalStateException("AI model not found (" + provider + " HTTP 404). "
                    + "Configured model: " + AiConfig.getModel()
                    + ". Set gemini.model=gemini-3.5-flash-lite in ai.properties."
                    + (detail.isBlank() ? "" : "\nDetails: " + detail));
        }
        if (code == 429) {
            return new IllegalStateException("AI API quota exceeded or rate limited (" + provider
                    + " HTTP 429). Please wait and try again or check your billing/quota."
                    + (detail.isBlank() ? "" : "\nDetails: " + detail));
        }
        return new IllegalStateException("AI API request failed (" + provider + " HTTP " + code + ")."
                + (detail.isBlank() ? "" : "\nDetails: " + detail));
    }

    // ================= FIRESTORE PERSISTENCE (medical_reports) =================

    public CompletableFuture<HealthReport> uploadImageAndSaveReport(
            HealthReport report, File localImage, String idToken
    ) {
        if (report == null || isBlank(report.getUserId()) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in to save your health report."));
        }
        CompletableFuture<String> uploadStep = (localImage != null && isBlank(report.getImageUrl()))
                ? cloudinaryService.uploadImage(localImage, CLOUDINARY_SUBFOLDER)
                : CompletableFuture.completedFuture(report.getImageUrl() == null ? "" : report.getImageUrl());

        return uploadStep.thenCompose(url -> {
            report.setImageUrl(url);
            return saveReportToFirestore(report, idToken);
        });
    }

    public CompletableFuture<HealthReport> saveReportToFirestore(HealthReport report, String idToken) {
        if (isBlank(report.getReportId())) {
            report.setReportId(HealthReport.generateReportId());
        }
        String docName;
        String commitUrl;
        try {
            docName = buildDocumentResourceName(report.getReportId());
            commitUrl = buildDocumentsBaseUrl() + ":commit";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fields = toFirestoreFields(report);

        JsonObject doc = new JsonObject();
        doc.addProperty("name", docName);
        doc.add("fields", fields);

        JsonObject pre = new JsonObject();
        pre.addProperty("exists", false);

        JsonArray transforms = new JsonArray();
        transforms.add(serverTimestampTransform("createdAt"));

        JsonObject write = new JsonObject();
        write.add("update", doc);
        write.add("currentDocument", pre);
        write.add("updateTransforms", transforms);

        JsonArray writes = new JsonArray();
        writes.add(write);
        JsonObject body = new JsonObject();
        body.add("writes", writes);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(commitUrl))
                .timeout(FIRESTORE_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + idToken)
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                .build();

        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        report.setCreatedAt(Instant.now().toString());
                        return report;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "saveReport(medical_reports)", resp.statusCode(), resp.body(),
                            "Could not save AI health report to Firebase.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex, "Firebase"); });
    }

    public CompletableFuture<List<HealthReport>> fetchReportsForUser(String userId, String idToken) {
        if (isBlank(userId) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new ProfileException("MISSING_AUTH", "Please sign in to view previous health reports."));
        }
        String url;
        try {
            url = buildDocumentsBaseUrl() + ":runQuery";
        } catch (IllegalStateException ex) {
            return CompletableFuture.failedFuture(new ProfileException("CONFIG_ERROR", ex.getMessage(), ex));
        }

        JsonObject fromCol = new JsonObject();
        fromCol.addProperty("collectionId", HealthReport.COLLECTION_MEDICAL_REPORTS);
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

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(FIRESTORE_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + idToken)
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                .build();

        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        List<HealthReport> list = new ArrayList<>();
                        JsonElement el = JsonParser.parseString(resp.body());
                        if (el.isJsonArray()) {
                            for (JsonElement item : el.getAsJsonArray()) {
                                if (item.isJsonObject() && item.getAsJsonObject().has("document")) {
                                    list.add(fromFirestoreDocument(item.getAsJsonObject().getAsJsonObject("document")));
                                }
                            }
                        }
                        list.sort(Comparator.comparing(
                                r -> r.getCreatedAt() == null ? "" : r.getCreatedAt(),
                                Comparator.reverseOrder()));
                        return list;
                    }
                    throw FirestoreUserService.translateHttpError(
                            "fetchReports(medical_reports)", resp.statusCode(), resp.body(),
                            "Could not load previous health reports.");
                })
                .exceptionally(ex -> { throw translateThrowable(ex, "Firebase"); });
    }

    // ================= JSON HELPERS (TESTABLE) =================

    public static JsonObject toFirestoreFields(HealthReport r) {
        JsonObject f = new JsonObject();
        putStr(f, "reportId", r.getReportId());
        putStr(f, "userId", r.getUserId());
        putStr(f, "petName", r.getPetName());
        putStr(f, "animalType", r.getAnimalType());
        putStr(f, "breed", r.getBreed());
        putStr(f, "age", r.getAge());
        putStr(f, "imageUrl", r.getImageUrl());
        putStr(f, "reportedSymptoms", r.getReportedSymptoms());
        putStr(f, "visibleObservations", r.getVisibleObservations());
        putStr(f, "possibleExplanations", r.getPossibleExplanations());
        putStr(f, "primaryAssessment", r.getPrimaryAssessment());
        putStr(f, "generalObservation", r.getGeneralObservation());
        putStr(f, "assessmentStatus", r.getAssessmentStatus());
        putStr(f, "warningSigns", r.getWarningSigns());
        putBool(f, "requiresVetAttention", r.isRequiresVetAttention());
        putStr(f, "riskLevel", r.getRiskLevel());
        putStr(f, "riskExplanation", r.getRiskExplanation());
        putStr(f, "recommendations", r.getRecommendations());
        putStr(f, "aiProvider", r.getAiProvider());
        return f;
    }

    public static HealthReport fromFirestoreDocument(JsonObject doc) {
        JsonObject f = doc != null && doc.has("fields") && doc.get("fields").isJsonObject()
                ? doc.getAsJsonObject("fields") : new JsonObject();
        String id = readStr(f, "reportId");
        if (isBlank(id) && doc != null && doc.has("name") && doc.get("name").isJsonPrimitive()) {
            String n = doc.get("name").getAsString();
            id = n.contains("/") ? n.substring(n.lastIndexOf('/') + 1) : n;
        }
        return new HealthReport(
                id,
                readStr(f, "userId"),
                readStr(f, "petName"),
                readStr(f, "animalType"),
                readStr(f, "breed"),
                readStr(f, "age"),
                readStr(f, "imageUrl"),
                readStr(f, "reportedSymptoms"),
                readStr(f, "visibleObservations"),
                readStr(f, "possibleExplanations"),
                readStr(f, "primaryAssessment"),
                readStr(f, "generalObservation"),
                readStr(f, "assessmentStatus"),
                readStr(f, "warningSigns"),
                readBool(f, "requiresVetAttention"),
                readStr(f, "riskLevel"),
                readStr(f, "riskExplanation"),
                readStr(f, "recommendations"),
                readStr(f, "aiProvider"),
                readTs(f, "createdAt")
        );
    }

    private static String stripMarkdownFences(String text) {
        if (text.startsWith("```")) {
            int firstNl = text.indexOf('\n');
            if (firstNl > 0) text = text.substring(firstNl + 1);
            if (text.endsWith("```")) text = text.substring(0, text.length() - 3);
        }
        return text.trim();
    }

    private static String detectMimeType(String name) {
        if (name == null) return "image/jpeg";
        String low = name.toLowerCase(Locale.ROOT);
        if (low.endsWith(".png")) return "image/png";
        return "image/jpeg";
    }

    private static String readPlainStr(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return "";
        JsonElement el = obj.get(key);
        return el.isJsonPrimitive() ? el.getAsString().trim() : el.toString();
    }

    private static String readPlainStrOrList(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return "";
        JsonElement el = obj.get(key);
        if (el.isJsonArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonElement item : el.getAsJsonArray()) {
                if (!sb.isEmpty()) sb.append("\n");
                sb.append("• ").append(item.isJsonPrimitive() ? item.getAsString() : item.toString());
            }
            return sb.toString().trim();
        }
        return el.isJsonPrimitive() ? el.getAsString().trim() : el.toString();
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

    private static String buildDocumentResourceName(String docId) {
        String projectId = FirebaseConfig.getProjectId();
        if (projectId == null || projectId.isBlank() || projectId.startsWith("YOUR_")) {
            throw new IllegalStateException("Firebase Project ID is not configured.");
        }
        return "projects/" + projectId.trim()
                + "/databases/" + FirebaseConfig.FIRESTORE_DATABASE_ID
                + "/documents/" + HealthReport.COLLECTION_MEDICAL_REPORTS + "/" + docId.trim();
    }

    private static void putStr(JsonObject f, String k, String v) {
        JsonObject w = new JsonObject();
        w.addProperty("stringValue", v == null ? "" : v.trim());
        f.add(k, w);
    }

    private static void putBool(JsonObject f, String k, boolean v) {
        JsonObject w = new JsonObject();
        w.addProperty("booleanValue", v);
        f.add(k, w);
    }

    private static String readStr(JsonObject f, String k) {
        if (f == null || !f.has(k) || !f.get(k).isJsonObject()) return "";
        JsonObject w = f.getAsJsonObject(k);
        return w.has("stringValue") && w.get("stringValue").isJsonPrimitive()
                ? w.get("stringValue").getAsString() : "";
    }

    private static boolean readBool(JsonObject f, String k) {
        if (f == null || !f.has(k) || !f.get(k).isJsonObject()) return false;
        JsonObject w = f.getAsJsonObject(k);
        return w.has("booleanValue") && w.get("booleanValue").isJsonPrimitive()
                && w.get("booleanValue").getAsBoolean();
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

    private RuntimeException translateThrowable(Throwable ex, String service) {
        Throwable cause = ex;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof ProfileException pe) return pe;
        if (cause instanceof IllegalStateException ise) return ise;
        if (cause instanceof IllegalArgumentException iae) return iae;
        if (cause instanceof HttpTimeoutException) {
            return new IllegalStateException(service + " request timed out. Please check your internet connection and try again.", cause);
        }
        if (cause instanceof ConnectException || cause instanceof UnknownHostException
                || cause instanceof UnresolvedAddressException || cause instanceof IOException) {
            return new IllegalStateException("Unable to reach " + service + ". Please check your internet connection.", cause);
        }
        return new IllegalStateException("Unexpected error communicating with " + service + ".", cause);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
