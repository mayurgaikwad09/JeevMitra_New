package com.techyuva.Services;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Shared request guard for Firestore REST read queries:
 *   1. In-flight deduplication (identical concurrent queries share one HTTP request).
 *   2. Short-TTL user-scoped in-memory cache (never leaks across users; cleared on logout
 *      and invalidated on writes).
 *   3. Controlled HTTP 429 retry respecting Retry-After header or exponential backoff
 *      with jitter (max 2 retries, stops on logout, never blocks the JavaFX UI thread).
 *   4. Global 429 cooldown so background pollers pause instead of hammering Firestore.
 */
public final class FirestoreRequestGuard {

    private static final FirestoreRequestGuard INSTANCE = new FirestoreRequestGuard();

    public static final long DEFAULT_CACHE_TTL_MS = 15_000L;
    public static final int MAX_429_RETRIES = 2;
    private static final long BASE_BACKOFF_MS = 2_000L;
    private static final long MAX_BACKOFF_MS = 30_000L;
    private static final long DEFAULT_429_COOLDOWN_MS = 30_000L;

    private record CacheEntry(HttpResponse<String> response, long expiresAtMs) {}

    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CompletableFuture<HttpResponse<String>>> inFlight = new ConcurrentHashMap<>();
    private final ScheduledExecutorService retryScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "jeevmitra-firestore-retry");
        t.setDaemon(true);
        return t;
    });

    private final AtomicLong cooldownUntilMs = new AtomicLong(0L);
    private final AtomicInteger deduplicatedCount = new AtomicInteger(0);
    private final AtomicInteger cacheHitCount = new AtomicInteger(0);
    private final AtomicInteger retry429Count = new AtomicInteger(0);

    private FirestoreRequestGuard() {}

    public static FirestoreRequestGuard getInstance() {
        return INSTANCE;
    }

    /** True when Firestore recently returned HTTP 429 and callers should skip background polling. */
    public boolean isInCooldown() {
        return System.currentTimeMillis() < cooldownUntilMs.get();
    }

    public long getRemainingCooldownSeconds() {
        long rem = cooldownUntilMs.get() - System.currentTimeMillis();
        return rem > 0 ? (rem + 999L) / 1000L : 0L;
    }

    public int getDeduplicatedCount() { return deduplicatedCount.get(); }
    public int getCacheHitCount() { return cacheHitCount.get(); }
    public int getRetry429Count() { return retry429Count.get(); }

    /**
     * Executes a Firestore read request with user-scoped caching, in-flight deduplication,
     * and bounded HTTP 429 exponential backoff with Retry-After support.
     */
    public CompletableFuture<HttpResponse<String>> executeQuery(
            HttpClient client,
            HttpRequest request,
            String scope,
            String queryKey
    ) {
        return executeQuery(client, request, scope, queryKey, DEFAULT_CACHE_TTL_MS, true);
    }

    public CompletableFuture<HttpResponse<String>> executeQuery(
            HttpClient client,
            HttpRequest request,
            String scope,
            String queryKey,
            long cacheTtlMs,
            boolean checkSessionOnRetry
    ) {
        String uid = SessionManager.getInstance().getCurrentUser();
        String userPart = (uid == null || uid.isBlank()) ? "anon" : uid.trim();
        String fullKey = userPart + "|" + scope + "|" + queryKey;

        // 1. Serve fresh user-scoped cached response if available
        if (cacheTtlMs > 0) {
            CacheEntry entry = cache.get(fullKey);
            if (entry != null && System.currentTimeMillis() < entry.expiresAtMs()) {
                cacheHitCount.incrementAndGet();
                return CompletableFuture.completedFuture(entry.response());
            }
        }

        // 2. Reuse an already-running identical request (in-flight deduplication)
        CompletableFuture<HttpResponse<String>> existing = inFlight.get(fullKey);
        if (existing != null) {
            deduplicatedCount.incrementAndGet();
            return existing;
        }

        CompletableFuture<HttpResponse<String>> result = new CompletableFuture<>();
        CompletableFuture<HttpResponse<String>> raced = inFlight.putIfAbsent(fullKey, result);
        if (raced != null) {
            deduplicatedCount.incrementAndGet();
            return raced;
        }

        sendWithRetry(client, request, fullKey, cacheTtlMs, 0, checkSessionOnRetry, result);
        return result;
    }

    private void sendWithRetry(
            HttpClient client,
            HttpRequest request,
            String fullKey,
            long cacheTtlMs,
            int attempt,
            boolean checkSessionOnRetry,
            CompletableFuture<HttpResponse<String>> result
    ) {
        if (checkSessionOnRetry && attempt > 0 && !SessionManager.getInstance().isAuthenticated()) {
            inFlight.remove(fullKey, result);
            result.completeExceptionally(new IllegalStateException("Session ended; cancelled retry."));
            return;
        }

        client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .whenComplete((resp, err) -> {
                    if (err != null) {
                        inFlight.remove(fullKey, result);
                        result.completeExceptionally(err);
                        return;
                    }
                    int code = resp.statusCode();
                    if (code >= 200 && code < 300) {
                        if (cacheTtlMs > 0) {
                            cache.put(fullKey, new CacheEntry(resp, System.currentTimeMillis() + cacheTtlMs));
                        }
                        inFlight.remove(fullKey, result);
                        result.complete(resp);
                        return;
                    }
                    if (code == 429) {
                        long retryAfterMs = parseRetryAfterMs(resp);
                        long cooldownMs = Math.max(retryAfterMs, DEFAULT_429_COOLDOWN_MS);
                        cooldownUntilMs.accumulateAndGet(System.currentTimeMillis() + cooldownMs, Math::max);

                        if (attempt < MAX_429_RETRIES
                                && (!checkSessionOnRetry || SessionManager.getInstance().isAuthenticated())) {
                            long backoffMs = retryAfterMs > 0
                                    ? Math.min(retryAfterMs, MAX_BACKOFF_MS)
                                    : computeBackoffMs(attempt);
                            retry429Count.incrementAndGet();
                            System.err.println("[FirestoreRequestGuard] HTTP 429 on " + fullKey
                                    + " — retry " + (attempt + 1) + "/" + MAX_429_RETRIES
                                    + " in " + backoffMs + "ms");
                            retryScheduler.schedule(
                                    () -> sendWithRetry(client, request, fullKey, cacheTtlMs,
                                            attempt + 1, checkSessionOnRetry, result),
                                    backoffMs,
                                    TimeUnit.MILLISECONDS
                            );
                            return;
                        }
                    }
                    inFlight.remove(fullKey, result);
                    result.complete(resp);
                });
    }

    /** Invalidates cached read results for a given collection/scope (e.g., after a write). */
    public void invalidateScope(String scope) {
        if (scope == null || scope.isBlank()) return;
        String marker = "|" + scope + "|";
        cache.keySet().removeIf(k -> k.contains(marker));
    }

    /** Clears all cached responses and in-flight references (called on logout). */
    public void clearAll() {
        cache.clear();
        inFlight.clear();
        cooldownUntilMs.set(0L);
    }

    public void resetMetrics() {
        deduplicatedCount.set(0);
        cacheHitCount.set(0);
        retry429Count.set(0);
    }

    public static long parseRetryAfterMs(HttpResponse<String> resp) {
        if (resp == null || resp.headers() == null) return 0L;
        String val = resp.headers().firstValue("Retry-After").orElse("").trim();
        if (val.isEmpty()) return 0L;
        try {
            long seconds = Long.parseLong(val);
            return seconds > 0 ? Math.min(seconds * 1000L, MAX_BACKOFF_MS) : 0L;
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    public static long computeBackoffMs(int attempt) {
        long exp = BASE_BACKOFF_MS * (1L << Math.min(attempt, 4));
        long jitter = ThreadLocalRandom.current().nextLong(0L, 400L);
        return Math.min(exp + jitter, MAX_BACKOFF_MS);
    }
}
