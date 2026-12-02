package com.cronos.web.i18n;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.FormatStyle;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Prices and dates as the visitor reads them, the same rules as the React app's lib/format.js: the store prices and
 * charges in US dollars; soles and euros are shown converted at an indicative rate.
 */
public final class Formats {
    public record Money(String code, String symbol, String name) { }

    public static final List<Money> CURRENCIES = List.of(
            new Money("PEN", "S/", "Peruvian soles"), new Money("USD", "$", "US dollars"), new Money("EUR", "€", "Euros"));
    /** Units of each currency per US dollar. Indicative only. */
    public static final Map<String, Double> RATES = Map.of("USD", 1.0, "PEN", 3.38, "EUR", 0.86);
    public static final String DEFAULT_CURRENCY = "USD";
    private static final Map<String, String> LOCALES = Map.of("es", "es-PE", "en", "en-US", "pt", "pt-BR");

    public record Status(String label, String tone) { }

    public static final Map<String, Status> ORDER_STATUS = Map.of(
            "PENDING", new Status("Awaiting payment", "amber"), "PAYMENT_PENDING", new Status("Payment in process", "amber"),
            "PAYMENT_FAILED", new Status("Payment not completed", "red"), "PAID", new Status("Paid", "green"),
            "PROCESSING", new Status("Preparing", "blue"), "SHIPPED", new Status("Shipped", "blue"),
            "DELIVERED", new Status("Delivered", "green"), "CANCELLED", new Status("Cancelled", "gray"),
            "REFUNDED", new Status("Refunded", "gray"));
    public static final Map<String, String> PAYMENT_TONE = Map.of("PENDING", "amber", "IN_PROCESS", "blue", "APPROVED", "green",
            "REJECTED", "red", "CANCELLED", "gray", "REFUNDED", "gray");

    private final String currency;
    private final Locale locale;
    private final ZoneId zone;

    public Formats(String language, String currency, ZoneId zone) {
        this.currency = currency;
        this.locale = Locale.forLanguageTag(LOCALES.getOrDefault(language, "en-US"));
        this.zone = zone;
    }

    public String getCurrency() { return currency; }
    public Locale getLocale() { return locale; }

    /** An amount exactly as charged or recorded, in its own currency (orders, payments, admin). */
    public String moneyExact(Object value, String code) {
        BigDecimal amount = decimal(value);
        NumberFormat format = NumberFormat.getCurrencyInstance(locale);
        format.setCurrency(Currency.getInstance(code == null ? "USD" : code));
        boolean whole = amount.stripTrailingZeros().scale() <= 0;
        format.setMinimumFractionDigits(whole ? 0 : 2);
        format.setMaximumFractionDigits(whole ? 0 : 2);
        return clean(format.format(amount));
    }

    public String moneyExact(Object value) {
        return moneyExact(value, "USD");
    }

    /** An amount already in the given currency, rounded like a price list. Peru writes "S/" before the amount. */
    public String amountIn(Object value, String code) {
        BigDecimal amount = decimal(value).setScale(0, RoundingMode.HALF_EVEN);
        if ("PEN".equals(code)) {
            NumberFormat plain = NumberFormat.getNumberInstance(locale);
            plain.setMaximumFractionDigits(0);
            return "S/ " + clean(plain.format(amount));
        }
        NumberFormat format = NumberFormat.getCurrencyInstance(locale);
        format.setCurrency(Currency.getInstance(code));
        format.setMinimumFractionDigits(0);
        format.setMaximumFractionDigits(0);
        return clean(format.format(amount));
    }

    /** A catalogue price shown in the visitor's currency. */
    public String money(Object value, String code) {
        String from = code == null ? "USD" : code;
        if (from.equals(currency) || !RATES.containsKey(currency) || !RATES.containsKey(from)) return moneyExact(value, from);
        double converted = decimal(value).doubleValue() / RATES.get(from) * RATES.get(currency);
        return amountIn(converted, currency);
    }

    public String money(Object value) {
        return money(value, "USD");
    }

    /** True when prices are being shown converted from the currency the store charges in. */
    public boolean converted(String code) {
        return !currency.equals(code == null ? "USD" : code);
    }

    public boolean converted() {
        return converted("USD");
    }

    public String shortId(Object id) {
        String text = id == null ? "" : String.valueOf(id);
        return "#" + text.substring(0, Math.min(8, text.length())).toUpperCase(Locale.ROOT);
    }

    public String dateTime(Object value) {
        Instant at = instant(value);
        return at == null ? "" : DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).withZone(zone).format(at);
    }

    public String date(Object value) {
        Instant at = instant(value);
        return at == null ? "" : DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale).withZone(zone).format(at);
    }

    /** "41mm" and "41" both read as "41 mm". */
    public String withUnit(Object value, String unit) {
        if (value == null || String.valueOf(value).isBlank()) return null;
        String text = String.valueOf(value).trim();
        Pattern end = Pattern.compile("\\s*" + Pattern.quote(unit) + "$", Pattern.CASE_INSENSITIVE);
        return end.matcher(text).find() ? end.matcher(text).replaceFirst(" " + unit) : text + " " + unit;
    }

    // The maps come from Map.of, which throws on a null key: an order without a status is shown as unknown.
    public String statusLabel(String status) {
        Status known = status == null ? null : ORDER_STATUS.get(status);
        return known == null ? status : known.label();
    }

    public String statusTone(String status) {
        Status known = status == null ? null : ORDER_STATUS.get(status);
        return known == null ? "gray" : known.tone();
    }

    public String paymentTone(String status) {
        return status == null ? "gray" : PAYMENT_TONE.getOrDefault(status, "gray");
    }

    public String symbol() {
        return CURRENCIES.stream().filter(c -> c.code().equals(currency)).map(Money::symbol).findFirst().orElse("$");
    }

    /** Thousands as the visitor writes them ("28,800" in English, "28.800" in Spanish), for figures such as stock. */
    public String number(Object value) {
        return NumberFormat.getIntegerInstance(locale).format(decimal(value));
    }

    public static BigDecimal decimal(Object value) {
        if (value == null) return BigDecimal.ZERO;
        if (value instanceof BigDecimal d) return d;
        if (value instanceof Number n) return new BigDecimal(n.toString());
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    static Instant instant(Object value) {
        if (value == null || String.valueOf(value).isBlank()) return null;
        String text = String.valueOf(value);
        try {
            return OffsetDateTime.parse(text).toInstant();
        } catch (DateTimeParseException ignored) {
            // no offset: the services write UTC
        }
        try {
            return LocalDateTime.parse(text).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** Java writes a narrow no-break space in some locales; browsers show it, but tests and copy-paste expect a space. */
    private static String clean(String text) {
        return text.replace(' ', ' ').replace(' ', ' ');
    }
}
