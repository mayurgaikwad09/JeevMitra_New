package com.techyuva.controller.Admincontroller;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.dao.LostFoundDao;
import com.techyuva.model.LostFoundReport;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Admin Controller for moderating, verifying, updating, and removing
 * Lost & Found pet reports in the shared Firestore collection: lost_found_reports.
 */
public class LostFoundAdminController {

    private static final Set<String> VALID_ADMIN_STATUSES = Set.of(
            LostFoundReport.STATUS_LOST,
            LostFoundReport.STATUS_FOUND,
            LostFoundReport.STATUS_REUNITED,
            LostFoundReport.STATUS_RETURNED_TO_OWNER,
            LostFoundReport.STATUS_CLOSED
    );

    private final LostFoundDao dao;
    private ScheduledExecutorService poller;
    private ScheduledFuture<?> pollingTask;

    public LostFoundAdminController() {
        this(new LostFoundDao());
    }

    public LostFoundAdminController(LostFoundDao dao) {
        this.dao = dao != null ? dao : new LostFoundDao();
    }

    public CompletableFuture<List<LostFoundReport>> fetchAllReports() {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in as Admin to load Lost & Found reports."));
        }
        return dao.fetchAllReports(session.getIdToken());
    }

    public CompletableFuture<LostFoundReport> setVerified(LostFoundReport report, boolean verified) {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in as Admin to verify reports."));
        }
        if (report == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Please select a report."));
        }
        return dao.setVerificationStatus(report, verified, session.getIdToken());
    }

    public CompletableFuture<LostFoundReport> updateStatus(LostFoundReport report, String newStatus) {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in as Admin to update report status."));
        }
        if (report == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Please select a report."));
        }
        String normalized = LostFoundReport.normalizeStatus(newStatus, report.getReportType());
        if (!VALID_ADMIN_STATUSES.contains(normalized)) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Invalid report status: " + newStatus));
        }
        return dao.updateReportStatus(report, normalized, session.getIdToken());
    }

    public CompletableFuture<Void> deleteReport(LostFoundReport report) {
        SessionManager session = SessionManager.getInstance();
        if (!session.isAuthenticated() || isBlank(session.getIdToken())) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in as Admin to remove reports."));
        }
        if (report == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Please select a report."));
        }
        return dao.deleteReport(report.getReportId(), session.getIdToken());
    }

    public synchronized void startAutoRefresh(
            int intervalSeconds,
            Consumer<List<LostFoundReport>> onData,
            Consumer<String> onError
    ) {
        stopAutoRefresh();
        int safeInterval = Math.max(5, Math.min(intervalSeconds, 30));
        poller = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "jeevmitra-admin-lostfound-poller");
            t.setDaemon(true);
            return t;
        });
        pollingTask = poller.scheduleAtFixedRate(() -> {
            if (!SessionManager.getInstance().isAuthenticated()) {
                return;
            }
            fetchAllReports().whenComplete((list, ex) -> {
                if (ex != null) {
                    if (onError != null) {
                        onError.accept(FirebaseAuthService.extractUserMessage(ex));
                    }
                } else if (onData != null) {
                    onData.accept(list);
                }
            });
        }, safeInterval, safeInterval, TimeUnit.SECONDS);
    }

    public synchronized void stopAutoRefresh() {
        if (pollingTask != null) {
            pollingTask.cancel(false);
            pollingTask = null;
        }
        if (poller != null) {
            poller.shutdownNow();
            poller = null;
        }
    }

    public static List<LostFoundReport> filterAdminReports(
            List<LostFoundReport> all,
            String rawQuery,
            String typeFilter,
            String statusFilter,
            String verifiedFilter
    ) {
        List<LostFoundReport> result = new ArrayList<>();
        if (all == null) {
            return result;
        }
        String q = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        for (LostFoundReport r : all) {
            if (!q.isEmpty() && !matchesQuery(r, q)) {
                continue;
            }
            if ("Lost".equalsIgnoreCase(typeFilter) && !r.isLostType()) {
                continue;
            }
            if ("Found".equalsIgnoreCase(typeFilter) && !r.isFoundType()) {
                continue;
            }
            if (statusFilter != null && !"All Status".equalsIgnoreCase(statusFilter)) {
                String expected = LostFoundReport.normalizeStatus(statusFilter, r.getReportType());
                if (!expected.equals(r.getStatus())) {
                    continue;
                }
            }
            if ("Verified".equalsIgnoreCase(verifiedFilter) && !r.isVerified()) {
                continue;
            }
            if ("Unverified".equalsIgnoreCase(verifiedFilter) && r.isVerified()) {
                continue;
            }
            result.add(r);
        }
        return result;
    }

    private static boolean matchesQuery(LostFoundReport r, String q) {
        return contains(r.getReportId(), q)
                || contains(r.getUserName(), q)
                || contains(r.getUserId(), q)
                || contains(r.getPetName(), q)
                || contains(r.getAnimalType(), q)
                || contains(r.getBreed(), q)
                || contains(r.getLocation(), q)
                || contains(r.getContactPhone(), q)
                || contains(r.getDescription(), q);
    }

    private static boolean contains(String haystack, String needleLower) {
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(needleLower);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
