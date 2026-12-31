package com.techyuva.controller;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.dao.EmergencyContactDao;
import com.techyuva.model.EmergencyContact;

import java.awt.Desktop;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

/**
 * Controller for per-user Emergency Contact management (stored in users/{uid})
 * and calling integration.
 *
 * Calling behavior:
 *   1. Opens system dialer (tel: URI) ONLY when an actual OS calling handler is registered.
 *   2. Otherwise returns UNSUPPORTED_FALLBACK with phone number so the View shows a
 *      friendly fallback dialog with Copy Number (never crashes or falsely claims a call was placed).
 */
public class EmergencyContactController {

    // Supports Indian mobile numbers: 9876543210, +91 9876543210, 919876543210 (first digit 6-9)
    private static final Pattern INDIAN_MOBILE_PATTERN = Pattern.compile("^(\\+?91)?[6-9][0-9]{9}$");

    private final EmergencyContactDao dao;
    private final DialerLauncher uriLauncher;
    private final BooleanSupplier telHandlerChecker;

    public EmergencyContactController() {
        this(
                new EmergencyContactDao(),
                EmergencyContactController::defaultUriLauncher,
                EmergencyContactController::hasRegisteredWindowsTelHandler
        );
    }

    public EmergencyContactController(EmergencyContactDao dao) {
        this(
                dao,
                EmergencyContactController::defaultUriLauncher,
                EmergencyContactController::hasRegisteredWindowsTelHandler
        );
    }

    public EmergencyContactController(
            EmergencyContactDao dao,
            DialerLauncher uriLauncher,
            BooleanSupplier telHandlerChecker
    ) {
        this.dao = dao != null ? dao : new EmergencyContactDao();
        this.uriLauncher = uriLauncher != null
                ? uriLauncher
                : EmergencyContactController::defaultUriLauncher;
        this.telHandlerChecker = telHandlerChecker != null
                ? telHandlerChecker
                : EmergencyContactController::hasRegisteredWindowsTelHandler;
    }

    /**
     * Loads the currently authenticated user's emergency contact from Firestore users/{uid}.
     */
    public CompletableFuture<LoadResult> loadEmergencyContact() {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getCurrentUser())) {
            return CompletableFuture.completedFuture(
                    LoadResult.error("Please sign in to load your emergency contact."));
        }

        return dao.fetchEmergencyContact()
                .thenApply(EmergencyContactController::evaluateLoadedContact)
                .exceptionally(ex -> LoadResult.error(FirebaseAuthService.extractUserMessage(ex)));
    }

    public static LoadResult evaluateLoadedContact(EmergencyContact contact) {
        if (contact == null || isBlank(contact.getPhoneNumber())) {
            return LoadResult.notSet();
        }
        String phoneError = validatePhoneNumber(contact.getPhoneNumber());
        if (phoneError != null) {
            return LoadResult.error(phoneError);
        }
        return LoadResult.found(contact);
    }

    /**
     * Validates contact name & Indian mobile number (+91 supported) and saves to users/{uid}.
     */
    public CompletableFuture<EmergencyContact> saveEmergencyContact(String contactName, String rawPhoneNumber) {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getCurrentUser())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to save your emergency contact."));
        }

        String validationError = validateContactInput(contactName, rawPhoneNumber);
        if (validationError != null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(validationError));
        }

        String formattedPhone = formatIndianPhoneNumber(rawPhoneNumber);
        EmergencyContact contact = new EmergencyContact(
                session.getCurrentUser(),
                contactName.trim(),
                formattedPhone,
                "Personal Emergency Contact",
                true
        );
        return dao.saveEmergencyContact(contact);
    }

    /**
     * Removes the authenticated user's saved emergency contact from users/{uid}.
     */
    public CompletableFuture<Void> removeEmergencyContact() {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getCurrentUser())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in to remove your emergency contact."));
        }
        return dao.removeEmergencyContact();
    }

    /**
     * Attempts to open the system dialer using tel:<number> ONLY if an actual
     * calling application is registered. Never claims a call was placed.
     */
    public CallResult initiateCall(EmergencyContact contact) {
        if (contact == null) {
            return CallResult.invalid("No emergency contact is saved yet. Please add one first.");
        }
        String phoneError = validatePhoneNumber(contact.getPhoneNumber());
        if (phoneError != null) {
            return CallResult.invalid(phoneError);
        }

        String displayNumber = contact.getPhoneNumber().trim();
        String telDigits = sanitizePhoneNumber(displayNumber);

        boolean dialerAvailable = false;
        try {
            dialerAvailable = telHandlerChecker.getAsBoolean();
        } catch (Exception ex) {
            System.err.println("[EmergencyContactController] Could not inspect tel handler: " + ex.getMessage());
        }

        if (dialerAvailable) {
            URI telUri = URI.create("tel:" + telDigits);
            try {
                if (uriLauncher.openUri(telUri)) {
                    return CallResult.handedOffToDialer(displayNumber,
                            "Opened your system calling application for " + displayNumber + ".\n\n"
                                    + "Please confirm and place the call there. No call has been placed automatically.");
                }
            } catch (Exception ex) {
                System.err.println("[EmergencyContactController] System dialer launch failed: " + ex.getMessage());
            }
        }

        return CallResult.unsupported(displayNumber,
                "No calling application is registered on this Windows device.\n\n"
                        + "Please copy " + displayNumber + " and call from your mobile phone.");
    }

    public static String validateContactInput(String contactName, String rawPhoneNumber) {
        if (isBlank(contactName)) {
            return "Please enter a contact name.";
        }
        return validatePhoneNumber(rawPhoneNumber);
    }

    public static String validatePhoneNumber(String rawPhone) {
        if (isBlank(rawPhone)) {
            return "Please enter a phone number.";
        }
        String sanitized = sanitizePhoneNumber(rawPhone);
        if (!INDIAN_MOBILE_PATTERN.matcher(sanitized).matches()) {
            return "Please enter a valid 10-digit Indian mobile number (with optional +91, e.g. +91 9876543210).";
        }
        return null;
    }

    /**
     * Normalizes a valid Indian mobile number to "+91 XXXXXXXXXX".
     */
    public static String formatIndianPhoneNumber(String rawPhone) {
        String digits = sanitizePhoneNumber(rawPhone).replace("+", "");
        if (digits.length() == 12 && digits.startsWith("91")) {
            digits = digits.substring(2);
        }
        return "+91 " + digits;
    }

    public static String sanitizePhoneNumber(String rawPhone) {
        if (rawPhone == null) {
            return "";
        }
        return rawPhone.trim().replaceAll("[\\s\\-()]", "");
    }

    public static boolean hasRegisteredWindowsTelHandler() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win")) {
            return Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE);
        }
        return regKeyHasValue(
                "HKEY_CURRENT_USER\\Software\\Microsoft\\Windows\\Shell\\Associations\\UrlAssociations\\tel\\UserChoice",
                "ProgId")
                || regKeyHasCommand("HKEY_CLASSES_ROOT\\tel\\shell\\open\\command");
    }

    private static boolean regKeyHasValue(String key, String valueName) {
        Process process = null;
        try {
            process = new ProcessBuilder("reg", "query", key, "/v", valueName)
                    .redirectErrorStream(true)
                    .start();
            String output = readAll(process);
            boolean ok = process.waitFor(3, TimeUnit.SECONDS) && process.exitValue() == 0;
            return ok && output.contains(valueName) && !output.toUpperCase(Locale.ROOT).contains("ERROR");
        } catch (Exception ex) {
            if (process != null) process.destroyForcibly();
            return false;
        }
    }

    private static boolean regKeyHasCommand(String key) {
        Process process = null;
        try {
            process = new ProcessBuilder("reg", "query", key)
                    .redirectErrorStream(true)
                    .start();
            String output = readAll(process);
            boolean ok = process.waitFor(3, TimeUnit.SECONDS) && process.exitValue() == 0;
            return ok && output.contains("REG_") && !output.toUpperCase(Locale.ROOT).contains("ERROR");
        } catch (Exception ex) {
            if (process != null) process.destroyForcibly();
            return false;
        }
    }

    private static String readAll(Process process) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private static boolean defaultUriLauncher(URI uri) throws Exception {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(uri);
            return true;
        }
        return false;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    @FunctionalInterface
    public interface DialerLauncher {
        boolean openUri(URI uri) throws Exception;
    }

    public enum LoadStatus {
        FOUND,
        NOT_SET,
        ERROR
    }

    public enum CallStatus {
        HANDED_OFF_TO_DIALER,
        UNSUPPORTED_FALLBACK,
        INVALID_CONTACT
    }

    public record LoadResult(LoadStatus status, EmergencyContact contact, String message) {
        public static LoadResult found(EmergencyContact contact) {
            return new LoadResult(LoadStatus.FOUND, contact, null);
        }

        public static LoadResult notSet() {
            return new LoadResult(LoadStatus.NOT_SET, null, null);
        }

        public static LoadResult error(String message) {
            return new LoadResult(LoadStatus.ERROR, null, message);
        }
    }

    public record CallResult(CallStatus status, String phoneNumber, String message) {
        public static CallResult handedOffToDialer(String phoneNumber, String message) {
            return new CallResult(CallStatus.HANDED_OFF_TO_DIALER, phoneNumber, message);
        }

        public static CallResult unsupported(String phoneNumber, String message) {
            return new CallResult(CallStatus.UNSUPPORTED_FALLBACK, phoneNumber, message);
        }

        public static CallResult invalid(String message) {
            return new CallResult(CallStatus.INVALID_CONTACT, null, message);
        }

        public boolean hasCopyablePhoneNumber() {
            return phoneNumber != null && !phoneNumber.isBlank();
        }
    }
}
