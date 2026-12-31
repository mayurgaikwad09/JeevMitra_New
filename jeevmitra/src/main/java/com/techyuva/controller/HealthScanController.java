package com.techyuva.controller;

import com.techyuva.Services.SessionManager;
import com.techyuva.dao.HealthReportDao;
import com.techyuva.model.HealthReport;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Controller for AI-assisted pet health assessment, report saving, and history retrieval.
 */
public class HealthScanController {

    private final HealthReportDao dao;
    private final AtomicBoolean analyzeInFlight = new AtomicBoolean(false);
    private final AtomicBoolean saveInFlight = new AtomicBoolean(false);

    public HealthScanController() {
        this(new HealthReportDao());
    }

    public HealthScanController(HealthReportDao dao) {
        this.dao = dao != null ? dao : new HealthReportDao();
    }

    public static String validateScanInput(
            File imageFile, String petName, String animalType, String ageText, boolean requireImage
    ) {
        if (requireImage && imageFile == null) {
            return "Please upload a clear image of your pet (JPG, JPEG, or PNG).";
        }
        if (imageFile != null) {
            if (!imageFile.exists() || !imageFile.isFile()) {
                return "The selected image file does not exist.";
            }
            String low = imageFile.getName().toLowerCase(Locale.ROOT);
            if (!(low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".png"))) {
                return "Unsupported image format. Please choose JPG, JPEG, or PNG.";
            }
            if (imageFile.length() == 0) {
                return "The selected image file is empty.";
            }
            if (imageFile.length() > 10L * 1024L * 1024L) {
                return "Image is too large. Please select an image smaller than 10 MB.";
            }
        }
        if (isBlank(petName)) {
            return "Please enter your pet's name.";
        }
        if (isBlank(animalType)) {
            return "Please select the animal type.";
        }
        if (isBlank(ageText)) {
            return "Please enter your pet's age.";
        }
        try {
            double val = Double.parseDouble(ageText.trim());
            if (!Double.isFinite(val) || val < 0 || val > 100) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            return "Please enter a valid numeric age between 0 and 100.";
        }
        return null;
    }

    public CompletableFuture<HealthReport> analyzePet(
            File imageFile,
            String petName,
            String animalType,
            String breed,
            String ageText,
            String ageUnit,
            String symptoms
    ) {
        String err = validateScanInput(imageFile, petName, animalType, ageText, true);
        if (err != null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(err));
        }
        if (!analyzeInFlight.compareAndSet(false, true)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("An AI health analysis is already in progress."));
        }
        String ageDisplay = ageText.trim() + " " + (isBlank(ageUnit) ? "Years" : ageUnit.trim());
        return dao.analyzePetHealth(imageFile, petName.trim(), animalType.trim(),
                breed == null ? "" : breed.trim(), ageDisplay, symptoms == null ? "" : symptoms.trim())
                .whenComplete((r, ex) -> analyzeInFlight.set(false));
    }

    public CompletableFuture<HealthReport> saveHealthReport(HealthReport report, File localImage) {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getCurrentUser()) || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to save your health report."));
        }
        if (report == null) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Run an AI health assessment before saving."));
        }
        if (!saveInFlight.compareAndSet(false, true)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("A report save is already in progress."));
        }
        report.setUserId(s.getCurrentUser().trim());
        return dao.uploadImageAndSaveReport(report, localImage, s.getIdToken())
                .whenComplete((r, ex) -> saveInFlight.set(false));
    }

    public CompletableFuture<List<HealthReport>> loadPreviousReports() {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated() || isBlank(s.getCurrentUser()) || isBlank(s.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to view previous health reports."));
        }
        return dao.fetchReportsForUser(s.getCurrentUser().trim(), s.getIdToken());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
