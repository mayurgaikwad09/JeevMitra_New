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
 * Loads Cloudinary unsigned-upload configuration without hardcoding secrets.
 * Only Cloud Name and Unsigned Upload Preset are ever used by this desktop client —
 * never embed or load a Cloudinary API Secret in the JavaFX application.
 *
 * Resolution order:
 * 1. Environment variables: CLOUDINARY_CLOUD_NAME, CLOUDINARY_UPLOAD_PRESET, CLOUDINARY_FOLDER
 * 2. JVM system properties: cloudinary.cloud.name, cloudinary.upload.preset, cloudinary.folder
 * 3. Local file:            cloudinary.properties (or fallback keys inside firebase.properties)
 */
public final class CloudinaryConfig {

    public static final String UPLOAD_API_BASE = "https://api.cloudinary.com/v1_1/";

    private static final String ENV_CLOUD_NAME = "CLOUDINARY_CLOUD_NAME";
    private static final String ENV_UPLOAD_PRESET = "CLOUDINARY_UPLOAD_PRESET";
    private static final String ENV_FOLDER = "CLOUDINARY_FOLDER";

    private static final String PROP_CLOUD_NAME = "cloudinary.cloud.name";
    private static final String PROP_UPLOAD_PRESET = "cloudinary.upload.preset";
    private static final String PROP_FOLDER = "cloudinary.folder";

    private static final String CLOUDINARY_PROPERTIES_FILE = "cloudinary.properties";
    private static final String FIREBASE_PROPERTIES_FILE = "firebase.properties";
    private static final String DEFAULT_FOLDER = "jeevmitra";

    private static volatile Properties cachedProperties;

    private CloudinaryConfig() {
        // Utility class
    }

    public static String getCloudName() {
        String cloudName = resolveValue(ENV_CLOUD_NAME, PROP_CLOUD_NAME);
        if (isPlaceholderOrBlank(cloudName)) {
            throw new IllegalStateException(
                    "Cloudinary cloud name is not configured. Set CLOUDINARY_CLOUD_NAME, "
                            + "pass -Dcloudinary.cloud.name=..., or create an untracked cloudinary.properties file "
                            + "(see cloudinary.properties.example)."
            );
        }
        return cloudName.trim();
    }

    public static String getUploadPreset() {
        String preset = resolveValue(ENV_UPLOAD_PRESET, PROP_UPLOAD_PRESET);
        if (isPlaceholderOrBlank(preset)) {
            throw new IllegalStateException(
                    "Cloudinary unsigned upload preset is not configured. Set CLOUDINARY_UPLOAD_PRESET, "
                            + "pass -Dcloudinary.upload.preset=..., or create an untracked cloudinary.properties file "
                            + "(see cloudinary.properties.example)."
            );
        }
        return preset.trim();
    }

    public static String getFolder() {
        String folder = resolveValue(ENV_FOLDER, PROP_FOLDER);
        if (folder == null || folder.isBlank() || folder.startsWith("YOUR_")) {
            return DEFAULT_FOLDER;
        }
        return trimSlashes(folder.trim());
    }

    public static String getUploadUrl() {
        return UPLOAD_API_BASE + getCloudName() + "/image/upload";
    }

    public static boolean isConfigured() {
        return !isPlaceholderOrBlank(resolveValue(ENV_CLOUD_NAME, PROP_CLOUD_NAME))
                && !isPlaceholderOrBlank(resolveValue(ENV_UPLOAD_PRESET, PROP_UPLOAD_PRESET));
    }

    public static void reload() {
        cachedProperties = null;
    }

    private static boolean isPlaceholderOrBlank(String value) {
        return value == null || value.isBlank() || value.trim().startsWith("YOUR_");
    }

    private static String trimSlashes(String value) {
        String result = value;
        while (result.startsWith("/")) {
            result = result.substring(1);
        }
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result.isEmpty() ? DEFAULT_FOLDER : result;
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

        synchronized (CloudinaryConfig.class) {
            if (cachedProperties != null) {
                return cachedProperties;
            }

            Properties loaded = new Properties();
            // Load firebase.properties first (optional fallback), then cloudinary.properties overrides it.
            loadFromCandidates(loaded, FIREBASE_PROPERTIES_FILE);
            loadFromCandidates(loaded, CLOUDINARY_PROPERTIES_FILE);

            cachedProperties = loaded;
            return loaded;
        }
    }

    private static void loadFromCandidates(Properties target, String fileName) {
        List<Path> candidatePaths = new ArrayList<>();
        candidatePaths.add(Path.of(fileName));
        candidatePaths.add(Path.of("jeevmitra", fileName));

        try {
            URL codeSourceUrl = CloudinaryConfig.class.getProtectionDomain().getCodeSource().getLocation();
            if (codeSourceUrl != null) {
                Path base = Path.of(codeSourceUrl.toURI()).toAbsolutePath().normalize();
                Path current = Files.isDirectory(base) ? base : base.getParent();
                for (int i = 0; i < 4 && current != null; i++) {
                    candidatePaths.add(current.resolve(fileName));
                    candidatePaths.add(current.resolve("jeevmitra").resolve(fileName));
                    current = current.getParent();
                }
            }
        } catch (URISyntaxException | SecurityException | IllegalArgumentException ignored) {
            // Fall through to classpath lookup
        }

        for (Path candidate : candidatePaths) {
            if (Files.isRegularFile(candidate)) {
                try (InputStream in = Files.newInputStream(candidate)) {
                    target.load(in);
                    return;
                } catch (IOException ignored) {
                    // Try next candidate
                }
            }
        }

        try (InputStream in = CloudinaryConfig.class.getResourceAsStream("/" + fileName)) {
            if (in != null) {
                target.load(in);
            }
        } catch (IOException ignored) {
            // Caller will report missing configuration
        }
    }
}
