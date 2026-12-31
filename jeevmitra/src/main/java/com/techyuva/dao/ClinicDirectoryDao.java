package com.techyuva.dao;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * Fetches REAL veterinary clinics from OpenStreetMap (Nominatim geocoding + Overpass API).
 * Zero hardcoded or fake clinic entries.
 */
public class ClinicDirectoryDao {

    private static final String NOMINATIM_SEARCH_URL = "https://nominatim.openstreetmap.org/search";
    private static final String OVERPASS_URL = "https://overpass-api.de/api/interpreter";
    private static final String USER_AGENT = "JeevMitra-AnimalRescue-JavaFX/1.0 (desktop-client)";
    private static final int SEARCH_RADIUS_METERS = 8000;

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public record ClinicInfo(
            String name,
            String address,
            String phone,
            double latitude,
            double longitude
    ) {
        public String directionsUrl() {
            return String.format(Locale.US,
                    "https://www.google.com/maps/dir/?api=1&destination=%.6f,%.6f",
                    latitude, longitude);
        }
    }

    /**
     * Geocodes a city/area query using OpenStreetMap Nominatim and returns nearby veterinary clinics.
     */
    public CompletableFuture<List<ClinicInfo>> searchByArea(String areaQuery) {
        if (areaQuery == null || areaQuery.isBlank()) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Please enter a city, area, or pincode to search."));
        }
        String encoded = URLEncoder.encode(areaQuery.trim(), StandardCharsets.UTF_8);
        String url = NOMINATIM_SEARCH_URL + "?format=json&limit=1&q=" + encoded;

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();

        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenCompose(resp -> {
                    if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                        return CompletableFuture.failedFuture(
                                new IllegalStateException("Location search failed (HTTP " + resp.statusCode() + ")."));
                    }
                    JsonElement parsed = JsonParser.parseString(resp.body());
                    if (!parsed.isJsonArray() || parsed.getAsJsonArray().isEmpty()) {
                        return CompletableFuture.failedFuture(
                                new IllegalArgumentException("No location found for \"" + areaQuery.trim() + "\"."));
                    }
                    JsonObject first = parsed.getAsJsonArray().get(0).getAsJsonObject();
                    double lat = Double.parseDouble(first.get("lat").getAsString());
                    double lon = Double.parseDouble(first.get("lon").getAsString());
                    return searchNearCoordinates(lat, lon);
                });
    }

    /**
     * Queries OpenStreetMap Overpass API for real veterinary clinics within 8 km of lat/lon.
     */
    public CompletableFuture<List<ClinicInfo>> searchNearCoordinates(double latitude, double longitude) {
        String ql = String.format(Locale.US,
                "[out:json][timeout:15];(node[\"amenity\"=\"veterinary\"](around:%d,%.6f,%.6f);"
                        + "way[\"amenity\"=\"veterinary\"](around:%d,%.6f,%.6f););out center 25;",
                SEARCH_RADIUS_METERS, latitude, longitude,
                SEARCH_RADIUS_METERS, latitude, longitude);

        String body = "data=" + URLEncoder.encode(ql, StandardCharsets.UTF_8);
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(OVERPASS_URL))
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", USER_AGENT)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        return CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                .thenApply(resp -> {
                    if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                        throw new IllegalStateException(
                                "Clinic directory service unavailable (HTTP " + resp.statusCode() + ").");
                    }
                    return parseOverpassResponse(resp.body());
                });
    }

    public static List<ClinicInfo> parseOverpassResponse(String jsonBody) {
        List<ClinicInfo> results = new ArrayList<>();
        if (jsonBody == null || jsonBody.isBlank()) return results;
        JsonObject root = JsonParser.parseString(jsonBody).getAsJsonObject();
        if (!root.has("elements") || !root.get("elements").isJsonArray()) return results;

        JsonArray elements = root.getAsJsonArray("elements");
        for (JsonElement el : elements) {
            if (!el.isJsonObject()) continue;
            JsonObject obj = el.getAsJsonObject();
            JsonObject tags = obj.has("tags") && obj.get("tags").isJsonObject()
                    ? obj.getAsJsonObject("tags") : new JsonObject();

            String name = tag(tags, "name");
            if (name == null || name.isBlank()) continue;

            Double lat = null;
            Double lon = null;
            if (obj.has("lat") && obj.has("lon")) {
                lat = obj.get("lat").getAsDouble();
                lon = obj.get("lon").getAsDouble();
            } else if (obj.has("center") && obj.get("center").isJsonObject()) {
                JsonObject c = obj.getAsJsonObject("center");
                if (c.has("lat") && c.has("lon")) {
                    lat = c.get("lat").getAsDouble();
                    lon = c.get("lon").getAsDouble();
                }
            }
            if (lat == null || lon == null) continue;

            StringBuilder addr = new StringBuilder();
            append(addr, tag(tags, "addr:street"));
            append(addr, tag(tags, "addr:suburb"));
            append(addr, tag(tags, "addr:city"));
            append(addr, tag(tags, "addr:postcode"));
            String fullAddr = !addr.isEmpty() ? addr.toString()
                    : (tag(tags, "addr:full") != null ? tag(tags, "addr:full") : "Address not listed in OpenStreetMap");

            String phone = firstNonBlank(tag(tags, "phone"), tag(tags, "contact:phone"));
            results.add(new ClinicInfo(name, fullAddr,
                    phone != null ? phone : "Not listed", lat, lon));
        }
        return results;
    }

    private static String tag(JsonObject tags, String key) {
        return tags != null && tags.has(key) && tags.get(key).isJsonPrimitive()
                ? tags.get(key).getAsString().trim() : null;
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        if (b != null && !b.isBlank()) return b;
        return null;
    }

    private static void append(StringBuilder sb, String part) {
        if (part == null || part.isBlank()) return;
        if (!sb.isEmpty()) sb.append(", ");
        sb.append(part);
    }
}
