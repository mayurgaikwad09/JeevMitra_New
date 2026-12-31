package com.techyuva.Services;

import com.techyuva.model.Appointment;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

import java.awt.Desktop;
import java.net.URI;
import java.util.Locale;

/**
 * Centralized Jitsi Meet URL builder, external system browser launcher,
 * and clipboard copy helper for JeevMitra pure JavaFX video consultations.
 *
 * No JavaFX WebView / WebEngine is used — Jitsi rooms always open in the
 * user's default system browser.
 *
 * To switch between the default and backup Jitsi server:
 *   1. Change JITSI_BASE_URL below to BACKUP_JITSI_BASE_URL, OR
 *   2. Pass -Djitsi.base.url=https://meet.ffmuc.net/ at launch, OR
 *   3. Set environment variable JITSI_BASE_URL=https://meet.ffmuc.net/
 *
 * Note: Opening a browser successfully does NOT verify Jitsi server health
 * (e.g. HTTP 502 Bad Gateway responses are only seen in the browser unless an
 * explicit server probe is run).
 */
public final class JitsiMeetService {

    /** Default Jitsi Meet server base URL. */
    public static final String DEFAULT_JITSI_BASE_URL = "https://meet.jit.si/";

    /** Backup Jitsi Meet server base URL (explicit switch only). */
    public static final String BACKUP_JITSI_BASE_URL = "https://meet.ffmuc.net/";

    /** Active default server — switched to BACKUP_JITSI_BASE_URL while meet.jit.si returns HTTP 502. */
    private static final String JITSI_BASE_URL = BACKUP_JITSI_BASE_URL;

    private static volatile HostServices hostServices;
    private static volatile String runtimeBaseUrlOverride;

    private JitsiMeetService() {
    }

    /** Registers JavaFX Application HostServices as a browser-launch fallback. */
    public static void setHostServices(HostServices services) {
        hostServices = services;
    }

    /** Allows explicit runtime configuration (e.g. by an admin setting). Pass null/blank to clear. */
    public static void setBaseUrlOverride(String baseUrl) {
        runtimeBaseUrlOverride = (baseUrl == null || baseUrl.isBlank()) ? null : normalizeBaseUrl(baseUrl);
    }

    /**
     * Returns the active Jitsi base URL (always ending with '/').
     * Precedence: runtime override -> -Djitsi.base.url -> JITSI_BASE_URL env -> constant default.
     */
    public static String getBaseUrl() {
        String override = runtimeBaseUrlOverride;
        if (override != null && !override.isBlank()) {
            return normalizeBaseUrl(override);
        }
        String sysProp = System.getProperty("jitsi.base.url");
        if (sysProp != null && !sysProp.isBlank()) {
            return normalizeBaseUrl(sysProp);
        }
        String env = System.getenv("JITSI_BASE_URL");
        if (env != null && !env.isBlank()) {
            return normalizeBaseUrl(env);
        }
        return normalizeBaseUrl(JITSI_BASE_URL);
    }

    public static String normalizeBaseUrl(String raw) {
        String trimmed = (raw == null || raw.isBlank()) ? DEFAULT_JITSI_BASE_URL : raw.trim();
        return trimmed.endsWith("/") ? trimmed : trimmed + "/";
    }

    /** Builds a validated meeting URL from the configured Jitsi base URL and room name. */
    public static String buildMeetingUrl(String roomName) {
        System.out.println("[Jitsi] Generating meeting URL");
        String cleanRoom = sanitizeRoomName(roomName);
        String url = getBaseUrl() + cleanRoom;
        validateMeetingUri(url);
        return url;
    }

    /**
     * Resolves the effective meeting URL for an appointment while keeping Doctor and User
     * in the exact same room. Custom non-Jitsi HTTPS URLs (e.g. manually scheduled links)
     * are preserved; Jitsi URLs always use the currently configured base URL so switching
     * between primary and backup servers applies consistently.
     */
    public static String resolveMeetingUrl(Appointment appointment) {
        if (appointment == null) {
            return buildMeetingUrl("JeevMitra-Consult");
        }
        String existingUrl = appointment.getMeetingUrl();
        if (existingUrl != null && !existingUrl.isBlank() && isValidHttpUrl(existingUrl)) {
            String lower = existingUrl.trim().toLowerCase(Locale.ROOT);
            if (!isKnownJitsiHost(lower)) {
                return existingUrl.trim();
            }
        }
        String roomId = appointment.getMeetingRoomId();
        if (roomId == null || roomId.isBlank()) {
            roomId = extractRoomFromJitsiUrl(existingUrl);
        }
        if (roomId == null || roomId.isBlank()) {
            roomId = appointment.buildDefaultRoomId();
        }
        return buildMeetingUrl(roomId);
    }

    /**
     * Opens the given meeting URL in the default external system browser.
     * Order:
     *   1. java.awt.Desktop.getDesktop().browse(URI)
     *   2. JavaFX HostServices.showDocument(url)
     *   3. Safe OS-specific ProcessBuilder fallback (Windows / macOS / Linux)
     *
     * @return true if a browser launcher succeeded, false otherwise.
     */
    public static boolean openMeetingInBrowser(String meetingUrl) {
        System.out.println("[Jitsi] Start meeting clicked");
        URI uri;
        try {
            uri = validateMeetingUri(meetingUrl);
        } catch (Exception ex) {
            ex.printStackTrace();
            showUnableToOpenAlert();
            return false;
        }

        String safeUrl = uri.toString();
        System.out.println("[Jitsi] Opening meeting in default browser");

        // 1. Java Desktop API
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri);
                System.out.println("[Jitsi] Meeting browser opened successfully");
                return true;
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
        System.out.println("[Jitsi] Desktop browser API unavailable");

        // 2. JavaFX HostServices fallback
        System.out.println("[Jitsi] Trying JavaFX HostServices fallback");
        if (tryHostServices(safeUrl)) {
            System.out.println("[Jitsi] Meeting browser opened successfully");
            return true;
        }

        // 3. Safe OS-specific ProcessBuilder fallback (no Runtime.exec concatenation)
        if (tryOsProcessFallback(safeUrl)) {
            System.out.println("[Jitsi] Meeting browser opened successfully");
            return true;
        }

        showUnableToOpenAlert();
        return false;
    }

    /** Testable seam for checking HostServices fallback without a live desktop. */
    public static boolean tryHostServices(String url) {
        HostServices hs = hostServices;
        if (hs == null || url == null || url.isBlank()) {
            return false;
        }
        try {
            hs.showDocument(url);
            return true;
        } catch (Exception ex) {
            ex.printStackTrace();
            return false;
        }
    }

    /** Safe OS-specific ProcessBuilder browser launch (argument-separated, no shell concatenation). */
    public static boolean tryOsProcessFallback(String url) {
        if (!isValidHttpUrl(url)) {
            return false;
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        ProcessBuilder pb;
        if (os.contains("win")) {
            pb = new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url);
        } else if (os.contains("mac")) {
            pb = new ProcessBuilder("open", url);
        } else if (os.contains("nix") || os.contains("nux") || os.contains("aix")) {
            pb = new ProcessBuilder("xdg-open", url);
        } else {
            return false;
        }
        try {
            pb.start();
            return true;
        } catch (Exception ex) {
            ex.printStackTrace();
            return false;
        }
    }

    /** Copies the meeting URL to the system clipboard and displays the confirmation alert. */
    public static boolean copyMeetingLink(String meetingUrl) {
        System.out.println("[Jitsi] Copying meeting link");
        try {
            URI uri = validateMeetingUri(meetingUrl);
            ClipboardContent content = new ClipboardContent();
            content.putString(uri.toString());
            boolean ok = Clipboard.getSystemClipboard().setContent(content);
            if (!ok) {
                throw new IllegalStateException("System clipboard rejected the meeting link.");
            }
            System.out.println("[Jitsi] Meeting link copied successfully");
            showAlertLater(Alert.AlertType.INFORMATION, "Meeting Link Copied",
                    "Meeting link copied successfully! You can paste it into your browser.");
            return true;
        } catch (Exception ex) {
            ex.printStackTrace();
            showAlertLater(Alert.AlertType.ERROR, "Unable to Copy Link",
                    "Could not copy the meeting link to your clipboard. Please select and copy the URL manually.");
            return false;
        }
    }

    public static URI validateMeetingUri(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("Meeting URL is empty.");
        }
        URI uri = URI.create(rawUrl.trim());
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme))) {
            throw new IllegalArgumentException("Meeting URL must use https:// or http://.");
        }
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("Meeting URL is missing a valid host.");
        }
        return uri;
    }

    public static boolean isValidHttpUrl(String rawUrl) {
        try {
            validateMeetingUri(rawUrl);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static String sanitizeRoomName(String roomName) {
        if (roomName == null || roomName.isBlank()) {
            return "JeevMitra-Consult";
        }
        String cleaned = roomName.trim().replaceAll("[^A-Za-z0-9_-]", "");
        return cleaned.isEmpty() ? "JeevMitra-Consult" : cleaned;
    }

    private static boolean isKnownJitsiHost(String lowerUrl) {
        String configuredBase = getBaseUrl().toLowerCase(Locale.ROOT);
        return lowerUrl.startsWith(DEFAULT_JITSI_BASE_URL.toLowerCase(Locale.ROOT))
                || lowerUrl.startsWith(BACKUP_JITSI_BASE_URL.toLowerCase(Locale.ROOT))
                || lowerUrl.startsWith(configuredBase);
    }

    private static String extractRoomFromJitsiUrl(String url) {
        if (url == null || url.isBlank()) {
            return "";
        }
        int slash = url.lastIndexOf('/');
        if (slash < 0 || slash + 1 >= url.length()) {
            return "";
        }
        String tail = url.substring(slash + 1).trim();
        int q = tail.indexOf('?');
        if (q >= 0) tail = tail.substring(0, q);
        int h = tail.indexOf('#');
        if (h >= 0) tail = tail.substring(0, h);
        return sanitizeRoomName(tail);
    }

    private static void showUnableToOpenAlert() {
        showAlertLater(Alert.AlertType.ERROR, "Unable to Open Meeting",
                "Unable to open the Jitsi meeting in your browser. Please copy the meeting link and open it manually.");
    }

    private static void showAlertLater(Alert.AlertType type, String title, String message) {
        Runnable show = () -> {
            Alert alert = new Alert(type);
            alert.setTitle(title);
            alert.setHeaderText(title);
            alert.setContentText(message);
            alert.showAndWait();
        };
        if (Platform.isFxApplicationThread()) {
            show.run();
        } else {
            Platform.runLater(show);
        }
    }
}
