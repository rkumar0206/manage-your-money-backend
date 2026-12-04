package com.rtb.manageyourmoneybackend.common.util;

import java.math.BigDecimal;
import java.security.InvalidParameterException;
import java.security.SecureRandom;

public class CommonAppUtil {

    private CommonAppUtil() {
    }

    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final String DIGITS = "0123456789";
    private static final String SPECIAL_CHARACTERS = "!@#$%^&*()-_=+[]{}|;:,.<>?/";
    private static final SecureRandom RANDOM = new SecureRandom();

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
}
