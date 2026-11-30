package com.webstore.commerce.domain;

import java.util.Locale;
import java.util.Objects;

/**
 * Canonical vocabulary used to match products and supplier offers.
 *
 * <p><strong>Platforms:</strong> values are trimmed and uppercased. The aliases
 * {@code PC} and {@code STEAM} are the same commercial platform and are stored
 * as {@code STEAM}.</p>
 *
 * <p><strong>Regions:</strong> values are trimmed and uppercased. {@code GLOBAL}
 * is a regular, explicitly declared region: it matches only another
 * {@code GLOBAL} value and is never used as an implicit wildcard. Matching
 * remains exact after normalization. This keeps the current no-implicit-
 * conversion rule and avoids accidentally pairing a regional product with an
 * offer from another region.</p>
 */
public final class CommercialVocabulary {

    public static final String PLATFORM_STEAM = "STEAM";
    public static final String PLATFORM_PC = "PC";
    public static final String REGION_GLOBAL = "GLOBAL";
    public static final String REGION_BRAZIL = "BR";

    private CommercialVocabulary() {
    }

    public static String normalizePlatform(String value) {
        String normalized = normalizeToken(value);
        if (normalized == null) {
            return null;
        }
        return switch (normalized) {
            case PLATFORM_PC, PLATFORM_STEAM -> PLATFORM_STEAM;
            default -> normalized;
        };
    }

    public static String normalizeRegion(String value) {
        return normalizeToken(value);
    }

    public static boolean platformMatches(String left, String right) {
        String normalizedLeft = normalizePlatform(left);
        String normalizedRight = normalizePlatform(right);
        return normalizedLeft != null && normalizedLeft.equals(normalizedRight);
    }

    public static boolean regionMatches(String left, String right) {
        String normalizedLeft = normalizeRegion(left);
        String normalizedRight = normalizeRegion(right);
        return normalizedLeft != null && normalizedLeft.equals(normalizedRight);
    }

    public static boolean hasPlatform(String value) {
        return normalizePlatform(value) != null;
    }

    public static boolean hasRegion(String value) {
        return normalizeRegion(value) != null;
    }

    private static String normalizeToken(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return normalized.isEmpty() ? null : normalized;
    }

    public static boolean sameCurrency(String left, String right) {
        return left != null && right != null
                && Objects.equals(left.trim().toUpperCase(Locale.ROOT), right.trim().toUpperCase(Locale.ROOT));
    }
}
