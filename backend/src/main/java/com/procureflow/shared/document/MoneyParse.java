package com.procureflow.shared.document;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Parses a human-entered decimal amount into integer minor units without
 * assuming one locale. Accepts {@code 1234.56}, {@code 1234,56},
 * {@code 1,234.56} and {@code 1.234,56}; a lone comma with one or two
 * trailing digits is a decimal comma, otherwise commas are thousands
 * separators. More than two decimals, non-numeric input or overflow is
 * rejected, never rounded silently.
 */
public final class MoneyParse {

    private MoneyParse() {
    }

    public static long parseMinor(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("amount is required");
        }
        String value = raw.trim()
                .replace('\u00A0', ' ')
                .replace("\u202F", "")
                .replace(" ", "");
        int lastComma = value.lastIndexOf(',');
        int lastDot = value.lastIndexOf('.');
        String normalized;
        if (lastComma >= 0 && lastDot >= 0) {
            char decimal = lastComma > lastDot ? ',' : '.';
            char thousands = decimal == ',' ? '.' : ',';
            normalized = value.replace(String.valueOf(thousands), "").replace(decimal, '.');
        } else if (lastComma >= 0) {
            int digitsAfter = value.length() - lastComma - 1;
            boolean decimalComma = value.indexOf(',') == lastComma && digitsAfter >= 1 && digitsAfter <= 2;
            normalized = decimalComma ? value.replace(',', '.') : value.replace(",", "");
        } else {
            normalized = value;
        }
        BigDecimal amount = new BigDecimal(normalized);
        if (amount.scale() > 2) {
            // A third decimal is an input error, not something to round away.
            throw new ArithmeticException("amount has more than two decimals");
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
    }
}
