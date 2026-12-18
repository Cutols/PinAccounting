package ua.ternopil.pinaccounting.pinaccounting.controller;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Shared number, currency, and badge formatters used across UI views and PDF reports.
 */
public final class UiFormatters {
    public static final int MONEY_SCALE = 3;
    private static final Locale UKRAINIAN = Locale.forLanguageTag("uk-UA");

    private UiFormatters() {
    }

    public static String money(BigDecimal amount) {
        BigDecimal value = normalize(amount);
        boolean hasFraction = value.stripTrailingZeros().scale() > 0;
        DecimalFormat format = createFormat(hasFraction ? "#,##0.00#" : "#,##0");
        return format.format(value) + " ₴";
    }

    public static String decimal(BigDecimal amount) {
        BigDecimal value = normalize(amount);
        return createFormat("#,##0.00#").format(value);
    }

    public static String editableDecimal(BigDecimal amount) {
        BigDecimal value = normalize(amount);
        DecimalFormat format = createFormat("0.00#");
        format.setGroupingUsed(false);
        return format.format(value);
    }

    public static String initials(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "?";
        }
        String[] parts = fullName.trim().split("\\s+");
        String first = parts[0].substring(0, 1);
        String last = parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : "";
        return (first + last).toUpperCase(UKRAINIAN);
    }

    private static BigDecimal normalize(BigDecimal amount) {
        if (amount == null) return BigDecimal.ZERO;
        BigDecimal rounded = amount.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        return rounded.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO : rounded;
    }

    private static DecimalFormat createFormat(String pattern) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(UKRAINIAN);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        DecimalFormat format = new DecimalFormat(pattern, symbols);
        format.setRoundingMode(RoundingMode.HALF_UP);
        format.setGroupingUsed(true);
        return format;
    }
}
