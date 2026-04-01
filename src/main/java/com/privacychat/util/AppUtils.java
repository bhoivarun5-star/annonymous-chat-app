package com.privacychat.util;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.HexFormat;

public final class AppUtils {

    private AppUtils() {
    }

    public static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    public static String normalize(String value) {
        return value == null ? null : value.trim();
    }

    public static Date now() {
        return Date.from(Instant.now());
    }

    public static Date fromInstant(Instant instant) {
        return instant == null ? null : Date.from(instant);
    }

    public static Instant toInstant(Date date) {
        return date == null ? null : date.toInstant();
    }

    public static String pairKey(String left, String right) {
        String[] values = new String[] { normalize(left), normalize(right) };
        if (values[0] == null || values[1] == null) {
            throw new IllegalArgumentException("pairKey requires non-null values");
        }
        Arrays.sort(values);
        return values[0] + ":" + values[1];
    }

    public static String distanceLabel(double distanceKm) {
        if (distanceKm < 1.0) {
            return "within 1 km";
        }
        if (distanceKm < 2.0) {
            return "within 2 km";
        }
        if (distanceKm < 5.0) {
            return "within 5 km";
        }
        if (distanceKm < 10.0) {
            return "within 10 km";
        }
        if (distanceKm < 25.0) {
            return "within 25 km";
        }
        return "farther than 25 km";
    }

    public static double roundToTenth(double value) {
        return Math.round(value * 10.0d) / 10.0d;
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }
}
