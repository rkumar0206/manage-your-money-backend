package com.rtb.manageyourmoneybackend.common.util;

import java.math.BigDecimal;
import java.security.InvalidParameterException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

public class CommonAppUtil {

    private CommonAppUtil() {
    }

    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final String DIGITS = "0123456789";
    private static final String SPECIAL_CHARACTERS = "!@#$%^&*()-_=+[]{}|;:,.<>?/";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int FIREBASE_AUTH_UID_LENGTH = 21;

    /**
     * JPQL's avg(...) return type isn't guaranteed to be BigDecimal across every
     * Hibernate version (it can come back as Double), so this normalizes whatever
     * Number comes back into a BigDecimal via its String form, rather than risking
     * precision loss from a Double->BigDecimal cast.
     */
    public static BigDecimal toBigDecimal(Object value) {
        return switch (value) {
            case null -> BigDecimal.ZERO;
            case BigDecimal bd -> bd;
            case Number num -> BigDecimal.valueOf(num.doubleValue());
            default -> new BigDecimal(value.toString());
        };
    }

    public static void validateIdField(Long id, String fieldName) {

        if (id == null || id <= 0) {
            throw new InvalidParameterException("%s must not be null or negative".formatted(fieldName));
        }
    }

    /**
     * Generates a random string of the specified length.
     *
     * @param length         The desired length of the generated string.
     * @param includeDigits  Whether to include numeric digits (0-9).
     * @param includeSpecial Whether to include special characters.
     * @return A randomly generated string.
     */
    public static String generateRandomString(int length, boolean includeDigits, boolean includeSpecial) {
        if (length < 0) {
            throw new IllegalArgumentException("Length must be non-negative.");
        }
        if (length == 0) {
            return "";
        }

        // Build the allowed character pool
        StringBuilder charPool = new StringBuilder(LETTERS);
        if (includeDigits) {
            charPool.append(DIGITS);
        }
        if (includeSpecial) {
            charPool.append(SPECIAL_CHARACTERS);
        }

        // Generate the random string
        StringBuilder result = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            int randomIndex = RANDOM.nextInt(charPool.length());
            result.append(charPool.charAt(randomIndex));
        }

        return result.toString();
    }

    public static String generateUid() {
        if (FIREBASE_AUTH_UID_LENGTH <= 0) {
            throw new IllegalArgumentException("UID length must be greater than 0");
        }

        String ALPHABET = LETTERS + DIGITS + "_";

        StringBuilder sb = new StringBuilder(FIREBASE_AUTH_UID_LENGTH);
        sb.append("rksdev_");
        for (int i = 0; i < FIREBASE_AUTH_UID_LENGTH; i++) {
            int index = RANDOM.nextInt(ALPHABET.length());
            sb.append(ALPHABET.charAt(index));
        }
        return sb.toString();
    }

    public static int getYear(Instant instant, ZoneId zoneId) {
        if (instant == null || zoneId == null) {
            throw new IllegalArgumentException("instant and zoneId must not be null");
        }
        return instant.atZone(zoneId).getYear();
    }

    public static int getYearUtc(Instant instant) {
        return getYear(instant, ZoneOffset.UTC);
    }

    /**
     * Calculates the number of days between two Instants (inclusive).
     * Example: Nov 1 to Nov 1 = 1 day. Nov 1 to Nov 30 = 30 days.
     */
    public static int calculateDays(Instant fromDate, Instant toDate) {
        if (fromDate == null || toDate == null) return 0;

        LocalDate start = LocalDate.ofInstant(fromDate, ZoneId.systemDefault());
        LocalDate end = LocalDate.ofInstant(toDate, ZoneId.systemDefault());

        // ChronoUnit.DAYS.between is exclusive (e.g., Nov 1 to Nov 2 = 1 day).
        // We add 1 to make it inclusive for billing purposes.
        long days = ChronoUnit.DAYS.between(start, end);

        return (int) days + 1;
    }

    /**
     * Calculates the inclusive number of months between two year/month combinations.
     * Example: (1, 2026, 1, 2026) -> 1 month
     * Example: (11, 2026, 2, 2027) -> 4 months (Nov, Dec, Jan, Feb)
     */
    public static int calculateMonthsBetween(Integer fromMonth, Integer fromYear, Integer toMonth, Integer toYear) {
        if (fromMonth == null || fromYear == null || toMonth == null || toYear == null) {
            return 0;
        }

        // Validation: Ensure To Date is not before From Date
        if (toYear < fromYear || (toYear.equals(fromYear) && toMonth < fromMonth)) {
            throw new IllegalArgumentException("To month cannot be before From month");
        }

        // Calculate the total months difference
        int yearDifference = toYear - fromYear;
        int monthDifference = toMonth - fromMonth;

        // (Years * 12) + Month Difference + 1 (to make it inclusive)
        return (yearDifference * 12) + monthDifference + 1;
    }

}
