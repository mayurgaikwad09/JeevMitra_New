package com.techyuva.model;

import java.util.Locale;

/**
 * Represents a single item shown in the JeevMitra global dashboard search dropdown.
 */
public final class SearchResultItem {

    public enum Category {
        PAGE("PAGE", "🧭"),
        QUICK_ACTION("QUICK ACTION", "⚡"),
        MY_PET("MY PET", "🐾"),
        RESCUE_REPORT("RESCUE REPORT", "🚨");

        private final String label;
        private final String defaultIcon;

        Category(String label, String defaultIcon) {
            this.label = label;
            this.defaultIcon = defaultIcon;
        }

        public String getLabel() {
            return label;
        }

        public String getDefaultIcon() {
            return defaultIcon;
        }
    }

    private final Category category;
    private final String id;
    private final String title;
    private final String subtitle;
    private final String icon;
    private final String searchableText;

    public SearchResultItem(
            Category category,
            String id,
            String title,
            String subtitle,
            String icon,
            String extraKeywords
    ) {
        this.category = category != null ? category : Category.PAGE;
        this.id = id == null ? "" : id.trim();
        this.title = title == null ? "" : title.trim();
        this.subtitle = subtitle == null ? "" : subtitle.trim();
        this.icon = (icon == null || icon.isBlank()) ? this.category.getDefaultIcon() : icon.trim();
        this.searchableText = buildSearchableText(
                this.title,
                this.subtitle,
                this.category.getLabel(),
                this.id,
                extraKeywords
        );
    }

    public boolean matchesNormalized(String normalizedQuery) {
        if (normalizedQuery == null || normalizedQuery.isBlank()) {
            return false;
        }
        String[] tokens = normalizedQuery.split(" ");
        for (String token : tokens) {
            if (!token.isEmpty() && !searchableText.contains(token)) {
                return false;
            }
        }
        return true;
    }

    private static String buildSearchableText(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p != null && !p.isBlank()) {
                sb.append(p.trim().toLowerCase(Locale.ROOT)).append(' ');
            }
        }
        return sb.toString();
    }

    public Category getCategory() {
        return category;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public String getIcon() {
        return icon;
    }

    public String getCategoryLabel() {
        return category.getLabel();
    }

    @Override
    public String toString() {
        return title + " (" + getCategoryLabel() + ")";
    }
}
