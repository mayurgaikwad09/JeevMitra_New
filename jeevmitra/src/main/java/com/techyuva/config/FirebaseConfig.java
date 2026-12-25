package com.techyuva.config;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Loads Firebase REST configuration without hardcoding secrets in source code.
 *
 * Resolution order for the Web API key:
 * 1. Environment variable: FIREBASE_API_KEY
 * 2. JVM system property:  firebase.api.key
 * 3. Local file:           firebase.properties (working directory, jeevmitra/, or classpath)
 */
public class FirebaseConfig {

    public static final String AUTH_URL =
            "https://identitytoolkit.googleapis.com/v1/accounts:";

    public static final String TOKEN_REFRESH_URL =
            "https://securetoken.googleapis.com/v1/token";

    public static final String FIRESTORE_BASE_URL =
            "https://firestore.googleapis.com/v1/projects/";

    public static final String FIRESTORE_DATABASE_ID = "(default)";

    private static final String ENV_API_KEY = "FIREBASE_API_KEY";
    private static final String PROP_API_KEY = "firebase.api.key";
    private static final String PROP_PROJECT_ID = "firebase.project.id";
    private static final String PROP_AUTH_DOMAIN = "firebase.auth.domain";
    private static final String PROPERTIES_FILE = "firebase.properties";

    private static volatile Properties cachedProperties;

    private FirebaseConfig() {
        // Utility class
    }

    public static String getApiKey() {
        String key = resolveValue(ENV_API_KEY, PROP_API_KEY);
        if (key == null || key.isBlank() || key.startsWith("YOUR_")) {
            throw new IllegalStateException(
                    "Firebase API key is not configured. Set the FIREBASE_API_KEY environment variable, "
                            + "pass -Dfirebase.api.key=..., or create an untracked firebase.properties file "
                            + "(see firebase.properties.example)."
            );
        }
        return key.trim();
    }

    public static String getProjectId() {
        return resolveValue("FIREBASE_PROJECT_ID", PROP_PROJECT_ID);
    }

    public static String getFirestoreUsersDocumentUrl(String uid) {
        return getFirestoreDocumentUrl("users", uid);
    }

    /**
     * Builds the Cloud Firestore REST collection URL (e.g., doctor_requests, rescue_requests).
     */
    public static String getFirestoreCollectionUrl(String collection) {
        String projectId = getProjectId();
        if (projectId == null || projectId.isBlank() || projectId.startsWith("YOUR_")) {
            throw new IllegalStateException(
                    "Firebase Project ID is not configured. Set FIREBASE_PROJECT_ID or firebase.project.id "
                            + "in firebase.properties (see firebase.properties.example)."
            );
        }
        if (collection == null || collection.isBlank()) {
            throw new IllegalArgumentException("Firestore collection name must not be empty.");
        }
        return FIRESTORE_BASE_URL + projectId.trim()
                + "/databases/" + FIRESTORE_DATABASE_ID + "/documents/" + collection.trim();
    }

    /**
     * Builds the Cloud Firestore REST document URL for a role collection
     * (users, doctor_requests, rescue_requests, or admins) keyed by Firebase Auth UID.
     */
    public static String getFirestoreDocumentUrl(String collection, String uid) {
        String projectId = getProjectId();
        if (projectId == null || projectId.isBlank() || projectId.startsWith("YOUR_")) {
            throw new IllegalStateException(
                    "Firebase Project ID is not configured. Set FIREBASE_PROJECT_ID or firebase.project.id "
                            + "in firebase.properties (see firebase.properties.example)."
            );
        }
        if (collection == null || collection.isBlank()) {
            throw new IllegalArgumentException("Firestore collection name must not be empty.");
        }
        if (uid == null || uid.isBlank()) {
            throw new IllegalArgumentException("User UID must not be empty.");
        }
        return FIRESTORE_BASE_URL + projectId.trim()
                + "/databases/" + FIRESTORE_DATABASE_ID + "/documents/"
                + collection.trim() + "/" + uid.trim();
    }

    public static String getAuthDomain() {
        return resolveValue("FIREBASE_AUTH_DOMAIN", PROP_AUTH_DOMAIN);
    }

    public static boolean isConfigured() {
        String key = resolveValue(ENV_API_KEY, PROP_API_KEY);
        return key != null && !key.isBlank() && !key.startsWith("YOUR_");
    }

    /** Clears cached properties (useful if configuration changes at runtime or in tests). */
    public static void reload() {
        cachedProperties = null;
    }

    private static String resolveValue(String envName, String propName) {
        String envVal = System.getenv(envName);
        if (envVal != null && !envVal.isBlank()) {
            return envVal.trim();
        }

        String sysPropVal = System.getProperty(propName);
        if (sysPropVal != null && !sysPropVal.isBlank()) {
            return sysPropVal.trim();
        }

        String fileVal = loadProperties().getProperty(propName);
        if (fileVal != null && !fileVal.isBlank()) {
            return fileVal.trim();
        }

        return null;
    }

    private static Properties loadProperties() {
        Properties props = cachedProperties;
        if (props != null) {
            return props;
        }

        synchronized (FirebaseConfig.class) {
            if (cachedProperties != null) {
                return cachedProperties;
            }

            Properties loaded = new Properties();
            List<Path> candidatePaths = new ArrayList<>();
            candidatePaths.add(Path.of(PROPERTIES_FILE));
            candidatePaths.add(Path.of("jeevmitra", PROPERTIES_FILE));

            // Also resolve relative to compiled classes (e.g., jeevmitra/target/classes -> jeevmitra/)
            // so VS Code Run/Debug works regardless of the process working directory.
            try {
                URL codeSourceUrl = FirebaseConfig.class.getProtectionDomain().getCodeSource().getLocation();
                if (codeSourceUrl != null) {
                    Path base = Path.of(codeSourceUrl.toURI()).toAbsolutePath().normalize();
                    Path current = Files.isDirectory(base) ? base : base.getParent();
                    for (int i = 0; i < 4 && current != null; i++) {
                        candidatePaths.add(current.resolve(PROPERTIES_FILE));
                        candidatePaths.add(current.resolve("jeevmitra").resolve(PROPERTIES_FILE));
                        current = current.getParent();
                    }
                }
            } catch (URISyntaxException | SecurityException | IllegalArgumentException ignored) {
                // Fall through to classpath lookup
            }

            boolean found = false;
            for (Path candidate : candidatePaths) {
                if (Files.isRegularFile(candidate)) {
                    try (InputStream in = Files.newInputStream(candidate)) {
                        loaded.load(in);
                        found = true;
                        break;
                    } catch (IOException ignored) {
                        // Fall through to next candidate
                    }
                }
            }

            if (!found) {
                try (InputStream in = FirebaseConfig.class.getResourceAsStream("/" + PROPERTIES_FILE)) {
                    if (in != null) {
                        loaded.load(in);
                    }
                } catch (IOException ignored) {
                    // Return empty properties; caller will handle missing required keys
                }
            }

            cachedProperties = loaded;
            return loaded;
        }
    }
}
