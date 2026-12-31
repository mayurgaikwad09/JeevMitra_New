package com.techyuva.Services;

import com.techyuva.controller.rescuecontroller.RescueReportController;
import com.techyuva.model.SearchResultItem;
import com.techyuva.model.SearchResultItem.Category;
import com.techyuva.model.rescuemodel.RescueReport;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Reusable global dashboard search engine separated from JavaFX UI code.
 * Indexes Navigation Pages, Quick Actions, actual My Pets data passed from the
 * existing application classes, and live Rescue Reports from Firebase Firestore.
 *
 * Never hardcodes fake pets or fake rescue reports.
 */
public class SearchService {

    private final List<SearchResultItem> pageItems = new ArrayList<>();
    private final List<SearchResultItem> quickActionItems = new ArrayList<>();
    private final List<SearchResultItem> petItems = new ArrayList<>();
    private final List<SearchResultItem> rescueReportItems = new ArrayList<>();

    private final ObservableList<SearchResultItem> allItems = FXCollections.observableArrayList();
    private final FilteredList<SearchResultItem> filteredItems = new FilteredList<>(allItems, item -> false);

    private String currentNormalizedQuery = "";

    public SearchService() {
        registerDefaultPagesAndActions();
        rebuildIndex();
    }

    /**
     * Normalizes user search input: trims, collapses repeated whitespace, lowercases.
     */
    public static String normalizeQuery(String rawQuery) {
        if (rawQuery == null) {
            return "";
        }
        return rawQuery.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public void registerDefaultPagesAndActions() {
        pageItems.clear();
        pageItems.add(new SearchResultItem(Category.PAGE, "Dashboard", "Dashboard",
                "Main overview and daily summary", "🏠", "home overview main"));
        pageItems.add(new SearchResultItem(Category.PAGE, "AI Health Scan", "AI Health Scan",
                "Analyze pet symptoms and health checks", "🩺", "health scan ai symptoms"));
        pageItems.add(new SearchResultItem(Category.PAGE, "Book Appointment", "Book Appointment",
                "Schedule a veterinary visit", "📅", "appointment vet doctor clinic booking"));
        pageItems.add(new SearchResultItem(Category.PAGE, "Report Rescue", "Report Rescue",
                "Report an injured or distressed animal", "🚨", "rescue injured animal emergency report"));
        pageItems.add(new SearchResultItem(Category.PAGE, "Adoption", "Adoption",
                "Browse animals available for adoption", "❤️", "adopt shelter pet"));
        pageItems.add(new SearchResultItem(Category.PAGE, "Lost & Found", "Lost & Found",
                "Search or post missing pets", "📍", "lost found missing pet"));
        pageItems.add(new SearchResultItem(Category.PAGE, "Marketplace", "Marketplace",
                "Pet food, beds, toys and essentials", "🛒", "shop buy food products store"));
        pageItems.add(new SearchResultItem(Category.PAGE, "Feeding Reminders", "Feeding Reminders",
                "Manage pet meals and schedules", "🔔", "reminder food schedule alarm"));
        pageItems.add(new SearchResultItem(Category.PAGE, "Profile", "Profile",
                "View and edit your account and pets", "👤", "account user settings my pets"));

        quickActionItems.clear();
        quickActionItems.add(new SearchResultItem(Category.QUICK_ACTION, "Scan Your Pet", "Scan Your Pet",
                "Start an AI health scan", "🩺", "ai health scan checkup"));
        quickActionItems.add(new SearchResultItem(Category.QUICK_ACTION, "Book Vet Appointment", "Book Vet Appointment",
                "Book a visit with a veterinarian", "📅", "doctor clinic appointment"));
        quickActionItems.add(new SearchResultItem(Category.QUICK_ACTION, "Report an Injured Animal",
                "Report an Injured Animal", "Submit a rescue report with photo & location", "🚨",
                "emergency injured rescue report"));
        quickActionItems.add(new SearchResultItem(Category.QUICK_ACTION, "Find a Pet for Adoption",
                "Find a Pet for Adoption", "Meet pets waiting for a home", "❤️", "adopt dog cat pet"));
    }

    /**
     * Replaces indexed pets with actual pet records from the application's existing sources
     * (deduplicated case-insensitively by pet name).
     */
    public synchronized void setPetItems(List<SearchResultItem> pets) {
        petItems.clear();
        if (pets != null) {
            Map<String, SearchResultItem> dedup = new LinkedHashMap<>();
            for (SearchResultItem item : pets) {
                if (item != null && !item.getTitle().isBlank()) {
                    dedup.putIfAbsent(item.getTitle().toLowerCase(Locale.ROOT), item);
                }
            }
            petItems.addAll(dedup.values());
        }
        rebuildIndex();
    }

    /**
     * Replaces indexed rescue reports with live reports fetched from Firestore rescue_reports.
     */
    public synchronized void setRescueReports(List<RescueReport> reports) {
        rescueReportItems.clear();
        if (reports != null) {
            for (RescueReport r : reports) {
                if (r == null) continue;
                String title = (r.getInjuryType() != null && !r.getInjuryType().isBlank()
                        ? r.getInjuryType() : "Rescue Report")
                        + (r.getReportId() != null && !r.getReportId().isBlank()
                        ? " — " + r.getReportId() : "");
                String subtitle = joinNonBlank(" • ",
                        r.getLocation(),
                        r.getStatus(),
                        truncate(r.getDescription(), 48));
                String keywords = joinNonBlank(" ",
                        r.getReportId(),
                        r.getInjuryType(),
                        r.getDescription(),
                        r.getLocation(),
                        r.getStatus(),
                        r.getCreatedAt(),
                        "rescue report injured animal");
                rescueReportItems.add(new SearchResultItem(
                        Category.RESCUE_REPORT,
                        r.getReportId(),
                        title,
                        subtitle,
                        "🚨",
                        keywords
                ));
            }
        }
        rebuildIndex();
    }

    /**
     * Asynchronously refreshes the user's actual Rescue Reports from Firestore using
     * the existing RescueReportController (never creates duplicate collections).
     */
    public CompletableFuture<List<RescueReport>> refreshRescueReportsAsync(RescueReportController controller) {
        if (controller == null || !SessionManager.getInstance().isAuthenticated()) {
            return CompletableFuture.completedFuture(List.of());
        }
        return controller.loadMyReports()
                .thenApply(list -> {
                    setRescueReports(list);
                    return list;
                })
                .exceptionally(ex -> {
                    System.err.println("[SearchService] Could not load rescue reports for search: " + ex.getMessage());
                    return List.of();
                });
    }

    /**
     * Applies live case-insensitive filtering and returns matching results immediately.
     */
    public synchronized FilteredList<SearchResultItem> search(String rawQuery) {
        currentNormalizedQuery = normalizeQuery(rawQuery);
        applyPredicate();
        return filteredItems;
    }

    public ObservableList<SearchResultItem> getAllItems() {
        return allItems;
    }

    public FilteredList<SearchResultItem> getFilteredItems() {
        return filteredItems;
    }

    public synchronized int getResultCount() {
        return filteredItems.size();
    }

    private synchronized void rebuildIndex() {
        allItems.setAll(pageItems);
        allItems.addAll(quickActionItems);
        allItems.addAll(petItems);
        allItems.addAll(rescueReportItems);
        applyPredicate();
    }

    private void applyPredicate() {
        String q = currentNormalizedQuery;
        if (q.isEmpty()) {
            filteredItems.setPredicate(item -> false);
        } else {
            filteredItems.setPredicate(item -> item != null && item.matchesNormalized(q));
        }
    }

    private static String joinNonBlank(String sep, String... parts) {
        List<String> nonBlank = new ArrayList<>();
        for (String p : parts) {
            if (p != null && !p.isBlank()) {
                nonBlank.add(p.trim());
            }
        }
        return String.join(sep, nonBlank);
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() <= max ? t : t.substring(0, max - 1) + "…";
    }
}
