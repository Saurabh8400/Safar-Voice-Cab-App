package com.safar.dto;

import java.util.regex.Pattern;

public final class ValidationPatterns {

    private ValidationPatterns() {}

    public static final String NAME_REGEX = "^[A-Za-z][A-Za-z .'-]{1,59}$";
    public static final String EMAIL_REGEX = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$";
    public static final String PHONE_REGEX = "^(?:\\+?91[- ]?)?[6-9]\\d{9}$";
    public static final String PLATE_REGEX = "^[A-Za-z]{2}[- ]?[0-9]{1,2}[- ]?[A-Za-z]{1,4}[- ]?[0-9]{1,4}$";
    public static final String DL_REGEX = "^[A-Za-z]{2}[- ]?[0-9]{2}[- ]?(?:[A-Za-z]{1,3}[- ]?)?[0-9]{4,11}$";
    public static final String PROMO_REGEX = "^[A-Za-z0-9]{3,20}$";
    public static final String UPI_REGEX = "^[A-Za-z0-9._-]{2,}@[A-Za-z]{2,}$";
    public static final String OTP_REGEX = "^\\d{4}$";

    public static final Pattern DL_PATTERN = Pattern.compile(DL_REGEX);
    public static final Pattern PHONE_PATTERN = Pattern.compile(PHONE_REGEX);
    public static final Pattern NAME_PATTERN = Pattern.compile(NAME_REGEX);
    public static final Pattern UPI_PATTERN = Pattern.compile(UPI_REGEX);

    public static String normalizePhone(String raw) {
        if (raw == null) return "";
        String cleaned = raw.trim().replaceAll("[\\s-]+", "");
        if (cleaned.matches("^[6-9]\\d{9}$")) {
            return "+91" + cleaned;
        }
        if (cleaned.matches("^91[6-9]\\d{9}$")) {
            return "+" + cleaned;
        }
        return cleaned;
    }
}
