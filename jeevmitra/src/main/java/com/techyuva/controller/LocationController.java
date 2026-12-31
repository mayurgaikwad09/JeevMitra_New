package com.techyuva.controller;

import com.techyuva.dao.LocationDao;
import com.techyuva.dao.LocationDao.LocationException;
import com.techyuva.model.LocationInfo;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Controller for one-shot current location detection and reverse geocoding.
 * Validates coordinates, prevents duplicate concurrent requests, and returns
 * structured LocationResult outcomes without touching JavaFX UI code.
 */
public class LocationController {

    private final LocationDao dao;
    private final AtomicBoolean detectionInFlight = new AtomicBoolean(false);

    public LocationController() {
        this(new LocationDao());
    }

    public LocationController(LocationDao dao) {
        this.dao = dao != null ? dao : new LocationDao();
    }

    /**
     * Detects the device's current location once and converts coordinates to a
     * readable address via OpenStreetMap Nominatim.
     * Never silently substitutes an IP-based or hardcoded location.
     */
    public CompletableFuture<LocationResult> detectCurrentLocation() {
        if (!detectionInFlight.compareAndSet(false, true)) {
            return CompletableFuture.completedFuture(
                    LocationResult.failure("IN_PROGRESS", "Location detection is already running..."));
        }

        return dao.detectDeviceCoordinates()
                .thenCompose(coords -> {
                    String coordError = validateCoordinates(coords.latitude(), coords.longitude());
                    if (coordError != null) {
                        return CompletableFuture.failedFuture(
                                new LocationException("INVALID_COORDINATES", coordError));
                    }
                    return dao.reverseGeocode(coords.latitude(), coords.longitude());
                })
                .thenApply(LocationResult::success)
                .exceptionally(ex -> {
                    Throwable cause = unwrapCause(ex);
                    if (cause instanceof LocationException le) {
                        return LocationResult.failure(le.getErrorCode(), le.getMessage());
                    }
                    return LocationResult.failure(
                            "LOCATION_ERROR",
                            "Could not detect your current location. Please enter the location manually.");
                })
                .whenComplete((res, err) -> detectionInFlight.set(false));
    }

    public static String validateCoordinates(double latitude, double longitude) {
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude)) {
            return "Detected coordinates are invalid. Please enter the location manually.";
        }
        if (latitude < -90.0 || latitude > 90.0 || longitude < -180.0 || longitude > 180.0) {
            return "Detected coordinates are out of valid range. Please enter the location manually.";
        }
        return null;
    }

    private static Throwable unwrapCause(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    public record LocationResult(boolean success, LocationInfo locationInfo, String errorCode, String message) {
        public static LocationResult success(LocationInfo info) {
            return new LocationResult(true, info, null, "Location detected successfully.");
        }

        public static LocationResult failure(String errorCode, String message) {
            return new LocationResult(false, null, errorCode, message);
        }
    }
}
