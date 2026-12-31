package com.techyuva.model;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * Represents a preliminary AI-assisted pet health assessment stored in the
 * Firestore collection: medical_reports.
 *
 * NOTE: This is strictly a preliminary guidance record and NOT a veterinary diagnosis.
 */
public class HealthReport {

    public static final String COLLECTION_MEDICAL_REPORTS = "medical_reports";

    public static final String RISK_LOW = "LOW";
    public static final String RISK_MODERATE = "MODERATE";
    public static final String RISK_HIGH = "HIGH";
    public static final String RISK_EMERGENCY = "EMERGENCY";
    public static final String RISK_INSUFFICIENT = "INSUFFICIENT_INFORMATION";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ID_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private String reportId;
    private String userId;
    private String petName;
    private String animalType;
    private String breed;
    private String age;
    private String imageUrl;
    private String reportedSymptoms;
    private String visibleObservations;
    private String possibleExplanations;
    private String primaryAssessment;
    private String generalObservation;
    private String assessmentStatus;
    private String warningSigns;
    private boolean requiresVetAttention;
    private String riskLevel;
    private String riskExplanation;
    private String recommendations;
    private String aiProvider;
    private String createdAt;

    public HealthReport() {
        this.reportId = "";
        this.userId = "";
        this.petName = "";
        this.animalType = "";
        this.breed = "";
        this.age = "";
        this.imageUrl = "";
        this.reportedSymptoms = "";
        this.visibleObservations = "";
        this.possibleExplanations = "";
        this.primaryAssessment = "";
        this.generalObservation = "";
        this.assessmentStatus = "";
        this.warningSigns = "";
        this.riskLevel = RISK_INSUFFICIENT;
        this.riskExplanation = "";
        this.recommendations = "";
        this.aiProvider = "";
        this.createdAt = "";
    }

    public HealthReport(
            String reportId,
            String userId,
            String petName,
            String animalType,
            String breed,
            String age,
            String imageUrl,
            String reportedSymptoms,
            String visibleObservations,
            String possibleExplanations,
            String primaryAssessment,
            String generalObservation,
            String assessmentStatus,
            String warningSigns,
            boolean requiresVetAttention,
            String riskLevel,
            String riskExplanation,
            String recommendations,
            String aiProvider,
            String createdAt
    ) {
        this.reportId = safe(reportId);
        this.userId = safe(userId);
        this.petName = safe(petName);
        this.animalType = safe(animalType);
        this.breed = safe(breed);
        this.age = safe(age);
        this.imageUrl = safe(imageUrl);
        this.reportedSymptoms = safe(reportedSymptoms);
        this.visibleObservations = safe(visibleObservations);
        this.possibleExplanations = safe(possibleExplanations);
        this.primaryAssessment = safe(primaryAssessment);
        this.generalObservation = safe(generalObservation);
        this.assessmentStatus = safe(assessmentStatus);
        this.warningSigns = safe(warningSigns);
        this.requiresVetAttention = requiresVetAttention;
        this.riskLevel = normalizeRiskLevel(riskLevel);
        this.riskExplanation = safe(riskExplanation);
        this.recommendations = safe(recommendations);
        this.aiProvider = safe(aiProvider);
        this.createdAt = safe(createdAt);
    }

    public static String generateReportId() {
        StringBuilder sb = new StringBuilder("JM-HSR-");
        for (int i = 0; i < 6; i++) {
            sb.append(ID_CHARS.charAt(RANDOM.nextInt(ID_CHARS.length())));
        }
        return sb.toString();
    }

    public static String normalizeRiskLevel(String raw) {
        if (raw == null || raw.isBlank()) return RISK_INSUFFICIENT;
        String up = raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        if (up.contains("EMERGENCY")) return RISK_EMERGENCY;
        if (up.contains("HIGH")) return RISK_HIGH;
        if (up.contains("MODERATE") || up.contains("MEDIUM")) return RISK_MODERATE;
        if (up.contains("LOW")) return RISK_LOW;
        if (up.contains("INSUFFICIENT") || up.contains("UNCLEAR") || up.contains("UNKNOWN")) {
            return RISK_INSUFFICIENT;
        }
        return RISK_INSUFFICIENT;
    }

    /** Returns [backgroundHex, textHex] for the risk urgency badge. */
    public static String[] riskBadgeColors(String level) {
        return switch (normalizeRiskLevel(level)) {
            case RISK_LOW -> new String[]{"#DCFCE7", "#166534"};
            case RISK_MODERATE -> new String[]{"#FEF9C3", "#854D0E"};
            case RISK_HIGH -> new String[]{"#FFEDD5", "#C2410C"};
            case RISK_EMERGENCY -> new String[]{"#FEE2E2", "#B91C1C"};
            default -> new String[]{"#E2E8F0", "#334155"};
        };
    }

    public String getRiskDisplayText() {
        return switch (normalizeRiskLevel(riskLevel)) {
            case RISK_LOW -> "LOW – Continue Monitoring";
            case RISK_MODERATE -> "MODERATE – Vet Consultation Recommended";
            case RISK_HIGH -> "HIGH – Prompt Vet Assessment Recommended";
            case RISK_EMERGENCY -> "EMERGENCY – Seek Immediate Vet Care";
            default -> "INSUFFICIENT INFORMATION";
        };
    }

    /** Builds prefilled notes text for the Appointment Booking workflow. */
    public String buildAppointmentNotes() {
        StringBuilder sb = new StringBuilder();
        sb.append("[AI Preliminary Health Scan");
        if (!safe(reportId).isBlank()) sb.append(" ").append(reportId);
        sb.append(" — Risk: ").append(riskLevel).append("]\n");
        if (!safe(reportedSymptoms).isBlank()) {
            sb.append("Reported Symptoms: ").append(reportedSymptoms).append("\n");
        }
        if (!safe(primaryAssessment).isBlank()) {
            sb.append("Summary: ").append(primaryAssessment).append("\n");
        }
        if (!safe(visibleObservations).isBlank()) {
            sb.append("Visible Observations: ").append(visibleObservations).append("\n");
        }
        sb.append("(Preliminary AI guidance only — please evaluate clinically.)");
        return sb.toString();
    }

    // --- Getters & Setters ---

    public String getReportId() { return reportId; }
    public void setReportId(String reportId) { this.reportId = safe(reportId); }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = safe(userId); }

    public String getPetName() { return petName; }
    public void setPetName(String petName) { this.petName = safe(petName); }

    public String getAnimalType() { return animalType; }
    public void setAnimalType(String animalType) { this.animalType = safe(animalType); }

    public String getBreed() { return breed; }
    public void setBreed(String breed) { this.breed = safe(breed); }

    public String getAge() { return age; }
    public void setAge(String age) { this.age = safe(age); }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = safe(imageUrl); }

    public String getReportedSymptoms() { return reportedSymptoms; }
    public void setReportedSymptoms(String reportedSymptoms) { this.reportedSymptoms = safe(reportedSymptoms); }

    public String getVisibleObservations() { return visibleObservations; }
    public void setVisibleObservations(String visibleObservations) { this.visibleObservations = safe(visibleObservations); }

    public String getPossibleExplanations() { return possibleExplanations; }
    public void setPossibleExplanations(String possibleExplanations) { this.possibleExplanations = safe(possibleExplanations); }

    public String getPrimaryAssessment() { return primaryAssessment; }
    public void setPrimaryAssessment(String primaryAssessment) { this.primaryAssessment = safe(primaryAssessment); }

    public String getGeneralObservation() { return generalObservation; }
    public void setGeneralObservation(String generalObservation) { this.generalObservation = safe(generalObservation); }

    public String getAssessmentStatus() { return assessmentStatus; }
    public void setAssessmentStatus(String assessmentStatus) { this.assessmentStatus = safe(assessmentStatus); }

    public String getWarningSigns() { return warningSigns; }
    public void setWarningSigns(String warningSigns) { this.warningSigns = safe(warningSigns); }

    public boolean isRequiresVetAttention() { return requiresVetAttention; }
    public void setRequiresVetAttention(boolean requiresVetAttention) { this.requiresVetAttention = requiresVetAttention; }

    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String riskLevel) { this.riskLevel = normalizeRiskLevel(riskLevel); }

    public String getRiskExplanation() { return riskExplanation; }
    public void setRiskExplanation(String riskExplanation) { this.riskExplanation = safe(riskExplanation); }

    public String getRecommendations() { return recommendations; }
    public void setRecommendations(String recommendations) { this.recommendations = safe(recommendations); }

    public String getAiProvider() { return aiProvider; }
    public void setAiProvider(String aiProvider) { this.aiProvider = safe(aiProvider); }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = safe(createdAt); }

    private static String safe(String s) { return s == null ? "" : s.trim(); }
}
