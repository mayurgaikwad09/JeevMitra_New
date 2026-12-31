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
 * Unified AI provider selector. Delegates all Gemini configuration and validation
 * to {@link GeminiConfig} to avoid duplicate loading logic.
 */
public final class AiConfig {

    public static final String PROVIDER_GEMINI = "gemini";
    public static final String PROVIDER_OPENAI = "openai";

    public static final String DEFAULT_GEMINI_MODEL = GeminiConfig.DEFAULT_MODEL;
    public static final String DEFAULT_OPENAI_MODEL = "gpt-4o-mini";

    public static final String GEMINI_API_BASE = GeminiConfig.API_BASE_URL;
    public static final String OPENAI_CHAT_URL =
            "https://api.openai.com/v1/chat/completions";

    private static final String PROPERTIES_FILE = "ai.properties";
    private static volatile Properties cachedProperties;

    private AiConfig() {}

    public static String getProvider() {
        String explicit = resolveValue(new String[]{"AI_PROVIDER"}, new String[]{"ai.provider", "AI_PROVIDER"});
        boolean hasGemini = GeminiConfig.isConfigured();
        boolean hasOpenAi = !isBlankOrPlaceholder(resolveOpenAiKey());

        if (!isBlankOrPlaceholder(explicit)) {
            String p = clean(explicit).toLowerCase(Locale.ROOT);
            if (PROVIDER_OPENAI.equals(p) && hasOpenAi) return PROVIDER_OPENAI;
            if (PROVIDER_GEMINI.equals(p)) return PROVIDER_GEMINI;
            return PROVIDER_OPENAI.equals(p) ? PROVIDER_OPENAI : PROVIDER_GEMINI;
        }
        if (hasGemini) return PROVIDER_GEMINI;
        if (hasOpenAi) return PROVIDER_OPENAI;
        return PROVIDER_GEMINI;
    }

    public static String getModel() {
        if (PROVIDER_GEMINI.equals(getProvider())) {
            return GeminiConfig.getModel();
        }
        String model = resolveValue(new String[]{"AI_MODEL"}, new String[]{"ai.model", "AI_MODEL"});
        return isBlankOrPlaceholder(model) ? DEFAULT_OPENAI_MODEL : clean(model);
    }

    public static String getApiKey() {
        if (PROVIDER_GEMINI.equals(getProvider())) {
            return GeminiConfig.getApiKey();
        }
        String key = resolveOpenAiKey();
        if (isBlankOrPlaceholder(key)) {
            throw new IllegalStateException(buildMissingConfigMessage());
        }
        return clean(key);
    }

    public static boolean isConfigured() {
        if (PROVIDER_GEMINI.equals(getProvider())) {
            return GeminiConfig.isConfigured();
        }
        return !isBlankOrPlaceholder(resolveOpenAiKey());
    }

    public static String getProviderDisplayLabel() {
        return getProvider() + " / " + getModel();
    }

    public static String getDiagnosticSummary() {
        return GeminiConfig.getDiagnosticSummary()
                + " | selectedProvider=" + getProvider()
                + " | openAiKey=" + (!isBlankOrPlaceholder(resolveOpenAiKey()) ? "DETECTED" : "NOT_CONFIGURED");
    }

    public static String buildMissingConfigMessage() {
        return GeminiConfig.buildMissingKeyMessage()
                + "\n\n(Optional alternative: set AI_PROVIDER=openai and OPENAI_API_KEY.)";
    }

    public static void reload() {
        cachedProperties = null;
        GeminiConfig.reload();
    }

    private static String resolveOpenAiKey() {
        return resolveValue(new String[]{"OPENAI_API_KEY"}, new String[]{"openai.api.key", "OPENAI_API_KEY"});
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

    private static boolean isBlankOrPlaceholder(String s) {
        if (s == null) return true;
        String trimmed = clean(s);
        if (trimmed.isEmpty()) return true;
        String up = trimmed.toUpperCase(Locale.ROOT);
        return up.startsWith("YOUR_") || up.equals("CHANGE_ME") || up.equals("REPLACE_ME");
    }

    private static String resolveValue(String[] envNames, String[] propNames) {
        for (String env : envNames) {
            String v = System.getenv(env);
            if (!isBlankOrPlaceholder(v)) return clean(v);
        }
        for (String prop : propNames) {
            String v = System.getProperty(prop);
            if (!isBlankOrPlaceholder(v)) return clean(v);
        }
        Properties p = loadProperties();
        for (String prop : propNames) {
            String v = p.getProperty(prop);
            if (!isBlankOrPlaceholder(v)) return clean(v);
        }
        return null;
    }

    private static Properties loadProperties() {
        Properties props = cachedProperties;
        if (props != null) return props;
        synchronized (AiConfig.class) {
            if (cachedProperties != null) return cachedProperties;
            Properties loaded = new Properties();
            List<Path> candidates = new ArrayList<>();
            candidates.add(Path.of(PROPERTIES_FILE));
            candidates.add(Path.of("jeevmitra", PROPERTIES_FILE));
            try {
                URL loc = AiConfig.class.getProtectionDomain().getCodeSource().getLocation();
                if (loc != null) {
                    Path base = Path.of(loc.toURI()).toAbsolutePath().normalize();
                    Path cur = Files.isDirectory(base) ? base : base.getParent();
                    for (int i = 0; i < 4 && cur != null; i++) {
                        candidates.add(cur.resolve(PROPERTIES_FILE));
                        candidates.add(cur.resolve("jeevmitra").resolve(PROPERTIES_FILE));
                        cur = cur.getParent();
                    }
                }
            } catch (URISyntaxException | SecurityException | IllegalArgumentException ignored) {}

            for (Path candidate : candidates) {
                Path normalized = candidate.toAbsolutePath().normalize();
                if (Files.isRegularFile(normalized)) {
                    try (var reader = Files.newBufferedReader(normalized, StandardCharsets.UTF_8)) {
                        loaded.load(reader);
                        cachedProperties = loaded;
                        return loaded;
                    } catch (IOException ignored) {}
                }
            }
            try (InputStream in = AiConfig.class.getResourceAsStream("/" + PROPERTIES_FILE)) {
                if (in != null) loaded.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            } catch (IOException ignored) {}
            cachedProperties = loaded;
            return loaded;
        }
    }
}
