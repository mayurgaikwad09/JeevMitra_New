package com.techyuva.dao;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.techyuva.model.LocationInfo;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.ConnectException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

/**
 * Data Access Object for one-shot OS device geolocation (Windows WinRT Geolocator)
 * and OpenStreetMap Nominatim reverse geocoding.
 *
 * - Never performs IP-based location approximation.
 * - Never hardcodes coordinates.
 * - Never tracks continuously (single request only).
 * - Contains zero JavaFX UI code.
 */
public class LocationDao {

    public static final String NOMINATIM_REVERSE_URL = "https://nominatim.openstreetmap.org/reverse";
    public static final String NOMINATIM_USER_AGENT = "JeevMitra-AnimalRescue-JavaFX/1.0 (desktop-client)";

    private static final int OS_GEOLOCATION_TIMEOUT_SECONDS = 20;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    private static final HttpClient SHARED_CLIENT = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    // One-shot Windows 10/11 native WinRT Geolocator script (zero extra dependencies)
    private static final String WINDOWS_GEOLOCATOR_SCRIPT =
            "$ErrorActionPreference = 'Stop'; "
                    + "Add-Type -AssemblyName System.Runtime.WindowsRuntime; "
                    + "$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | "
                    + "Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and "
                    + "$_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]; "
                    + "function Await($WinRtTask, $ResultType) { "
                    + "$asTask = $asTaskGeneric.MakeGenericMethod($ResultType); "
                    + "$netTask = $asTask.Invoke($null, @($WinRtTask)); "
                    + "if (-not $netTask.Wait(15000)) { throw 'TIMEOUT' }; "
                    + "return $netTask.Result }; "
                    + "[Windows.Devices.Geolocation.Geolocator,Windows.Devices.Geolocation,ContentType=WindowsRuntime] | Out-Null; "
                    + "$access = Await ([Windows.Devices.Geolocation.Geolocator]::RequestAccessAsync()) "
                    + "([Windows.Devices.Geolocation.GeolocationAccessStatus]); "
                    + "if ($access -eq 'Denied') { Write-Output 'STATUS:DENIED'; exit 0 }; "
                    + "if ($access -ne 'Allowed') { Write-Output ('STATUS:' + $access); exit 0 }; "
                    + "$geo = New-Object Windows.Devices.Geolocation.Geolocator; "
                    + "$geo.DesiredAccuracy = [Windows.Devices.Geolocation.PositionAccuracy]::Default; "
                    + "$pos = Await ($geo.GetGeopositionAsync()) ([Windows.Devices.Geolocation.Geoposition]); "
                    + "$lat = $pos.Coordinate.Point.Position.Latitude.ToString([System.Globalization.CultureInfo]::InvariantCulture); "
                    + "$lon = $pos.Coordinate.Point.Position.Longitude.ToString([System.Globalization.CultureInfo]::InvariantCulture); "
                    + "Write-Output ('OK:' + $lat + ',' + $lon)";

    private final HttpClient httpClient;

    public LocationDao() {
        this(SHARED_CLIENT);
    }

    public LocationDao(HttpClient httpClient) {
        this.httpClient = httpClient != null ? httpClient : SHARED_CLIENT;
    }

    /**
     * Requests a single one-shot latitude/longitude reading from the Windows native
     * Geolocation API. Throws typed LocationException if permission is denied,
     * location is unavailable, unsupported, or times out.
     */
    public CompletableFuture<Coordinates> detectDeviceCoordinates() {
        return CompletableFuture.supplyAsync(() -> {
            String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (!osName.contains("win")) {
                throw new LocationException(
                        "UNSUPPORTED_OS",
                        "Automatic device location is currently supported on Windows 10/11. "
                                + "Please enter the animal's location manually.");
            }

            Process process = null;
            try {
                ProcessBuilder pb = new ProcessBuilder(
                        "powershell.exe",
                        "-NoProfile",
                        "-NonInteractive",
                        "-ExecutionPolicy", "Bypass",
                        "-Command", WINDOWS_GEOLOCATOR_SCRIPT
                );
                pb.redirectErrorStream(true);
                process = pb.start();

                StringBuilder outputBuilder = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (!outputBuilder.isEmpty()) {
                            outputBuilder.append('\n');
                        }
                        outputBuilder.append(line.trim());
                    }
                }

                boolean finished = process.waitFor(OS_GEOLOCATION_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    throw new LocationException(
                            "TIMEOUT",
                            "Location detection timed out. Please try again or enter the location manually.");
                }

                return parseWindowsGeolocatorOutput(outputBuilder.toString(), process.exitValue());
            } catch (LocationException le) {
                throw le;
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                if (process != null) {
                    process.destroyForcibly();
                }
                throw new LocationException(
                        "INTERRUPTED",
                        "Location detection was interrupted. Please enter the location manually.", ie);
            } catch (IOException ex) {
                throw new LocationException(
                        "LOCATION_UNAVAILABLE",
                        "Could not access Windows Location Services. Please enter the location manually.", ex);
            }
        });
    }

    /**
     * Parses stdout from the Windows WinRT Geolocator helper script.
     */
    public static Coordinates parseWindowsGeolocatorOutput(String rawOutput, int exitCode) {
        String output = rawOutput == null ? "" : rawOutput.trim();
        for (String line : output.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.equals("STATUS:DENIED")) {
                throw new LocationException(
                        "PERMISSION_DENIED",
                        "Location permission is denied in Windows.\n\n"
                                + "To enable it: open Windows Settings → Privacy & security → Location, "
                                + "turn on Location services and 'Let desktop apps access your location', "
                                + "or enter the location manually.");
            }
            if (trimmed.startsWith("STATUS:")) {
                throw new LocationException(
                        "LOCATION_UNAVAILABLE",
                        "Device location is currently unavailable (" + trimmed.substring(7)
                                + "). Please enter the location manually.");
            }
            if (trimmed.startsWith("OK:")) {
                String coordsPart = trimmed.substring(3).trim();
                String[] parts = coordsPart.split(",");
                if (parts.length != 2) {
                    throw new LocationException(
                            "INVALID_COORDINATES",
                            "Received invalid coordinates from device location service. "
                                    + "Please enter the location manually.");
                }
                try {
                    double lat = Double.parseDouble(parts[0].trim());
                    double lon = Double.parseDouble(parts[1].trim());
                    return new Coordinates(lat, lon);
                } catch (NumberFormatException ex) {
                    throw new LocationException(
                            "INVALID_COORDINATES",
                            "Could not parse detected coordinates. Please enter the location manually.", ex);
                }
            }
        }

        if (output.toUpperCase(Locale.ROOT).contains("TIMEOUT")) {
            throw new LocationException(
                    "TIMEOUT",
                    "Device location request timed out. Please enter the location manually.");
        }
        throw new LocationException(
                "LOCATION_UNAVAILABLE",
                "Could not determine your device location (exit " + exitCode
                        + "). Please enter the location manually.");
    }

    /**
     * Converts latitude & longitude into a readable address using OpenStreetMap Nominatim
     * following its usage policy (descriptive User-Agent, single user-triggered call).
     */
    public CompletableFuture<LocationInfo> reverseGeocode(double latitude, double longitude) {
        String latStr = String.format(Locale.ROOT, "%.6f", latitude);
        String lonStr = String.format(Locale.ROOT, "%.6f", longitude);
        String url = NOMINATIM_REVERSE_URL
                + "?format=jsonv2&lat=" + latStr
                + "&lon=" + lonStr
                + "&zoom=14&addressdetails=1";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("User-Agent", NOMINATIM_USER_AGENT)
                .header("Accept", "application/json")
                .header("Accept-Language", "en")
                .GET()
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(resp -> {
                    int status = resp.statusCode();
                    if (status >= 200 && status < 300) {
                        return parseNominatimResponse(latitude, longitude, resp.body());
                    }
                    if (status == 429) {
                        throw new LocationException(
                                "GEOCODE_RATE_LIMITED",
                                "Address lookup service is temporarily busy. Please try again shortly "
                                        + "or enter the location manually.");
                    }
                    throw new LocationException(
                            "GEOCODE_ERROR",
                            "Could not convert coordinates to an address (HTTP " + status
                                    + "). Please enter the location manually.");
                })
                .exceptionally(this::rethrowFriendly);
    }

    /**
     * Parses an OpenStreetMap Nominatim reverse-geocode JSON response into LocationInfo.
     */
    public static LocationInfo parseNominatimResponse(double latitude, double longitude, String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw new LocationException(
                    "GEOCODE_INVALID",
                    "Received an empty response from the address lookup service. "
                            + "Please enter the location manually.");
        }

        JsonObject json;
        try {
            JsonElement parsed = JsonParser.parseString(rawJson);
            if (parsed == null || !parsed.isJsonObject()) {
                throw new LocationException(
                        "GEOCODE_INVALID",
                        "Received an invalid response from the address lookup service. "
                                + "Please enter the location manually.");
            }
            json = parsed.getAsJsonObject();
        } catch (JsonSyntaxException ex) {
            throw new LocationException(
                    "GEOCODE_INVALID",
                    "Could not read the address lookup response. Please enter the location manually.", ex);
        }

        if (json.has("error")) {
            throw new LocationException(
                    "GEOCODE_ERROR",
                    "Address could not be found for the detected coordinates. "
                            + "Please enter the location manually.");
        }

        JsonObject address = (json.has("address") && json.get("address").isJsonObject())
                ? json.getAsJsonObject("address") : new JsonObject();

        String city = firstNonBlank(
                readString(address, "city"),
                readString(address, "town"),
                readString(address, "village"),
                readString(address, "suburb"),
                readString(address, "county"),
                readString(address, "state_district")
        );
        String state = readString(address, "state");
        String country = readString(address, "country");

        List<String> parts = new ArrayList<>();
        if (!isBlank(city)) parts.add(city.trim());
        if (!isBlank(state)) parts.add(state.trim());
        if (!isBlank(country)) parts.add(country.trim());

        String formatted = String.join(", ", parts);
        if (formatted.isBlank()) {
            String displayName = readString(json, "display_name");
            formatted = isBlank(displayName) ? "" : displayName.trim();
        }
        if (formatted.isBlank()) {
            throw new LocationException(
                    "GEOCODE_INVALID",
                    "No readable address was returned for your location. Please enter the location manually.");
        }

        return new LocationInfo(
                latitude,
                longitude,
                city == null ? "" : city.trim(),
                state == null ? "" : state.trim(),
                country == null ? "" : country.trim(),
                formatted
        );
    }

    private LocationInfo rethrowFriendly(Throwable ex) {
        Throwable cause = ex;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof LocationException le) {
            throw le;
        }
        if (cause instanceof HttpTimeoutException) {
            throw new LocationException(
                    "TIMEOUT",
                    "Address lookup timed out. Please check your internet connection "
                            + "or enter the location manually.", cause);
        }
        if (cause instanceof ConnectException
                || cause instanceof UnknownHostException
                || cause instanceof UnresolvedAddressException
                || cause instanceof IOException) {
            throw new LocationException(
                    "NETWORK_ERROR",
                    "No internet connection to look up your address. "
                            + "Please enter the location manually.", cause);
        }
        throw new LocationException(
                "GEOCODE_ERROR",
                "Failed to convert your coordinates into an address. Please enter the location manually.", cause);
    }

    private static String readString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return null;
        }
        return obj.get(key).getAsString();
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (!isBlank(v)) {
                return v;
            }
        }
        return null;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public record Coordinates(double latitude, double longitude) {
    }

    public static class LocationException extends RuntimeException {
        private final String errorCode;

        public LocationException(String errorCode, String message) {
            super(message);
            this.errorCode = errorCode != null ? errorCode : "LOCATION_ERROR";
        }

        public LocationException(String errorCode, String message, Throwable cause) {
            super(message, cause);
            this.errorCode = errorCode != null ? errorCode : "LOCATION_ERROR";
        }

        public String getErrorCode() {
            return errorCode;
        }
    }
}
