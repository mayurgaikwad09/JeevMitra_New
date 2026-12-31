package com.techyuva.payment.config;

import java.util.Map;
import java.util.Optional;

/**
 * Authoritative server-side product catalog matching MarketplacePage.java.
 * Ensures totals are ALWAYS computed and validated server-side (never trusting client amounts).
 */
public final class ProductCatalog {

    public record CatalogProduct(String productId, String name, String category, int priceInr) {}

    private static final Map<String, CatalogProduct> PRODUCTS = Map.ofEntries(
            Map.entry("JM-PRD-001", new CatalogProduct("JM-PRD-001", "Royal Canin Dog Food", "Food", 1299)),
            Map.entry("JM-PRD-002", new CatalogProduct("JM-PRD-002", "Whiskas Cat Food", "Food", 499)),
            Map.entry("JM-PRD-003", new CatalogProduct("JM-PRD-003", "Pet Collar", "Accessories", 299)),
            Map.entry("JM-PRD-004", new CatalogProduct("JM-PRD-004", "Pet Toy Set", "Toys", 399)),
            Map.entry("JM-PRD-005", new CatalogProduct("JM-PRD-005", "Multivitamin Tablets", "Health Care", 599)),
            Map.entry("JM-PRD-006", new CatalogProduct("JM-PRD-006", "Pet Shampoo", "Hygiene", 349)),
            Map.entry("JM-PRD-007", new CatalogProduct("JM-PRD-007", "Pet Bed", "Accessories", 899)),
            Map.entry("JM-PRD-008", new CatalogProduct("JM-PRD-008", "Dog Treats", "Food", 199))
    );

    private ProductCatalog() {}

    public static Optional<CatalogProduct> findById(String productId) {
        if (productId == null || productId.isBlank()) return Optional.empty();
        return Optional.ofNullable(PRODUCTS.get(productId.trim()));
    }
}
