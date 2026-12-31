package com.techyuva.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * Loads and validates the Google Gemini API configuration from local ai.properties
 * or environment variables without hardcoding, printing, or logging the API key.
 *
 * Expected property inside jeevmitra/ai.properties:
 *   gemini.api.key=YOUR_ACTUAL_KEY
 *   gemini.model=gemini-2.0-flash   (optional; defaults to gemini-2.0-flash)
 */
public final class GeminiConfig {

    public static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";
    public static final String API_BASE_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/";

    private static final String PROPERTIES_FILE = "ai.properties";
    private static final String[] KEY_ENV_NAMES = {
            "GEMINI_API_KEY", "GOOGLE_API_KEY", "GOOGLE_AI_API_KEY"
    };
    private static final String[] KEY_PROP_NAMES = {
            "gemini.api.key", "google.api.key", "google.ai.api.key",
            "GEMINI_API_KEY", "GOOGLE_API_KEY", "GOOGLE_AI_API_KEY"
    };
    private static final String[] MODEL_ENV_NAMES = {"GEMINI_MODEL", "AI_MODEL"};
    private static final String[] MODEL_PROP_NAMES = {"gemini.model", "ai.model", "GEMINI_MODEL", "AI_MODEL"};

    private static volatile Properties cachedProperties;
    private static volatile String loadedSourcePath = "NOT_FOUND";
    private static volatile boolean diagnosticsLogged = false;

    private GeminiConfig() {}

    /** Returns the validated Gemini API key or throws an IllegalStateException explaining setup. */
    public static String getApiKey() {
        refreshIfUnconfigured();
        String key = resolveKeyInternal();
        logDiagnosticsOnce();
        if (!isValidKeyFormat(key)) {
            throw new IllegalStateException(buildMissingKeyMessage());
        }
        return clean(key);
    }

    /** True only when a non-empty, non-placeholder Gemini API key is configured. */
    public static boolean isConfigured() {
        refreshIfUnconfigured();
        boolean ok = isValidKeyFormat(resolveKeyInternal());
        logDiagnosticsOnce();
        return ok;
    }

    /** Returns the configured vision-capable Gemini model (defaults to gemini-2.0-flash). */
    public static String getModel() {
        refreshIfUnconfigured();
        String model = resolveValue(MODEL_ENV_NAMES, MODEL_PROP_NAMES);
        return isBlankOrPlaceholder(model) ? DEFAULT_MODEL : clean(model);
    }

    /** Builds the Gemini generateContent endpoint URL for the configured model. */
    public static String getGenerateContentUrl() {
        return API_BASE_URL + getModel() + ":generateContent";
    }

    public static String getLoadedSourcePath() {
        loadProperties();
        return loadedSourcePath;
    }

    /** Safe diagnostic line — NEVER includes the API key value. */
    public static String getDiagnosticSummary() {
        loadProperties();
        boolean detected = isValidKeyFormat(resolveKeyInternal());
        return "[GeminiConfig] ai.properties=" + loadedSourcePath
                + " | gemini.api.key=" + (detected ? "DETECTED" : "NOT_CONFIGURED")
                + " | source=" + (detected ? describeKeySource() : "NONE")
                + " | model=" + getModel();
    }

    public static void logDiagnosticsOnce() {
        if (!diagnosticsLogged) {
            diagnosticsLogged = true;
            System.out.println(getDiagnosticSummary());
        }
    }

    public static String buildMissingKeyMessage() {
        return "Gemini API key is not configured yet.\n\n"
                + "Paste your Gemini API key into:\n"
                + "  jeevmitra/ai.properties\n"
                + "using the property:\n"
                + "  gemini.api.key=YOUR_ACTUAL_KEY\n\n"
                + "(Or set environment variable GEMINI_API_KEY and restart VS Code.)\n"
                + "Current config file detected: " + getLoadedSourcePath() + "\n"
                + "Note: ai.properties is listed in .gitignore — never commit your key to Git.";
    }

    public static void reload() {
        cachedProperties = null;
        diagnosticsLogged = false;
    }

    private static void refreshIfUnconfigured() {
        // Re-read disk when not yet configured so editing ai.properties takes effect immediately.
        if (!isValidKeyFormat(resolveKeyInternal())) {
            cachedProperties = null;
            diagnosticsLogged = false;
        }
    }

    private static String resolveKeyInternal() {
        return resolveValue(KEY_ENV_NAMES, KEY_PROP_NAMES);
    }

    private static String describeKeySource() {
        for (String env : KEY_ENV_NAMES) {
            if (isValidKeyFormat(System.getenv(env))) return "env:" + env;
        }
        for (String prop : KEY_PROP_NAMES) {
            if (isValidKeyFormat(System.getProperty(prop))) return "sysprop:" + prop;
        }
        Properties fileProps = loadProperties();
        for (String prop : KEY_PROP_NAMES) {
            if (isValidKeyFormat(fileProps.getProperty(prop))) return "file:" + prop;
        }
        return "NONE";
    }

    static boolean isValidKeyFormat(String value) {
        if (isBlankOrPlaceholder(value)) return false;
        String cleaned = clean(value);
        return cleaned.length() >= 10 && !cleaned.contains(" ");
    }

    private static boolean isBlankOrPlaceholder(String s) {
        if (s == null) return true;
        String trimmed = clean(s);
        if (trimmed.isEmpty()) return true;
        String up = trimmed.toUpperCase(Locale.ROOT);
        return up.startsWith("YOUR_")
                || up.equals("CHANGE_ME")
                || up.equals("REPLACE_ME")
                || up.equals("<YOUR_API_KEY>");
    }

    private static String clean(String value) {
        if (value == null) return "";
        String s = value.trim();
        if (s.length() >= 2
                && ((s.startsWith("\"") && s.endsWith("\""))
                || (s.startsWith("'") && s.endsWith("'")))) {
            s = s.substring(1, s.length() - 1).trim();
        }
        return s;
    }

    private static String resolveValue(String[] envNames, String[] propNames) {
        for (String envName : envNames) {
            String envVal = System.getenv(envName);
            if (!isBlankOrPlaceholder(envVal)) return clean(envVal);
        }
        for (String propName : propNames) {
            String sysVal = System.getProperty(propName);
            if (!isBlankOrPlaceholder(sysVal)) return clean(sysVal);
        }
        Properties fileProps = loadProperties();
        for (String propName : propNames) {
            String fileVal = fileProps.getProperty(propName);
            if (!isBlankOrPlaceholder(fileVal)) return clean(fileVal);
        }
        return null;
    }

    private static Properties loadProperties() {
        Properties props = cachedProperties;
        if (props != null) return props;
        synchronized (GeminiConfig.class) {
            if (cachedProperties != null) return cachedProperties;
            Properties loaded = new Properties();
            String source = "NOT_FOUND";

            List<Path> candidates = new ArrayList<>();
            candidates.add(Path.of(PROPERTIES_FILE));
            candidates.add(Path.of("jeevmitra", PROPERTIES_FILE));
            candidates.add(Path.of("src", "main", "resources", PROPERTIES_FILE));
            candidates.add(Path.of("jeevmitra", "src", "main", "resources", PROPERTIES_FILE));

            try {
                URL loc = GeminiConfig.class.getProtectionDomain().getCodeSource().getLocation();
                if (loc != null) {
                    Path base = Path.of(loc.toURI()).toAbsolutePath().normalize();
                    Path cur = Files.isDirectory(base) ? base : base.getParent();
                    for (int i = 0; i < 4 && cur != null; i++) {
                        candidates.add(cur.resolve(PROPERTIES_FILE));
                        candidates.add(cur.resolve("jeevmitra").resolve(PROPERTIES_FILE));
                        candidates.add(cur.resolve("src").resolve("main").resolve("resources").resolve(PROPERTIES_FILE));
                        cur = cur.getParent();
                    }
                }
            } catch (URISyntaxException | SecurityException | IllegalArgumentException ignored) {
                // Fall through to classpath lookup
            }

            for (Path candidate : candidates) {
                Path normalized = candidate.toAbsolutePath().normalize();
                if (Files.isRegularFile(normalized)) {
                    try (var reader = Files.newBufferedReader(normalized, StandardCharsets.UTF_8)) {
                        loaded.load(reader);
                        source = normalized.toString();
                        break;
                    } catch (IOException ignored) {
                        // Try next candidate
                    }
                }
            }

            if ("NOT_FOUND".equals(source)) {
                try (InputStream in = GeminiConfig.class.getResourceAsStream("/" + PROPERTIES_FILE)) {
                    if (in != null) {
                        loaded.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                        source = "classpath:/" + PROPERTIES_FILE;
                    }
                } catch (IOException ignored) {
                    // Caller reports missing configuration
                }
            }

            loadedSourcePath = source;
            cachedProperties = loaded;
            return loaded;
        }
    }
}
