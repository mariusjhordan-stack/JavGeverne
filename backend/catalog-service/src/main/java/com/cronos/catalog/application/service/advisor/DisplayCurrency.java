package com.cronos.catalog.application.service.advisor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * The currency the customer reads prices in. The store prices and charges in US dollars; soles and euros are
 * indicative conversions at the same rates the web shop shows (backend/web-service/src/main/js/lib/format.js, RATES).
 */
enum DisplayCurrency {
    USD("1", "US dollars", "dólares"),
    PEN("3.38", "Peruvian soles", "soles"),
    EUR("0.86", "euros", "euros");

    private final BigDecimal perDollar;
    private final String english;
    private final String spanish;

    DisplayCurrency(String perDollar, String english, String spanish) {
        this.perDollar = new BigDecimal(perDollar);
        this.english = english;
        this.spanish = spanish;
    }

    /** USD when the code is missing or unknown. */
    static DisplayCurrency of(String code) {
        if (code != null) {
            for (DisplayCurrency c : values()) {
                if (c.name().equalsIgnoreCase(code.trim())) {
                    return c;
                }
            }
        }
        return USD;
    }

    BigDecimal toUsd(BigDecimal amount) {
        return amount.divide(perDollar, 2, RoundingMode.HALF_UP);
    }

    /** A price stored in US dollars, as the customer reads it, rounded like a price list: "S/ 30,927". */
    String price(BigDecimal usd) {
        return amount(usd.multiply(perDollar));
    }

    /** An amount already in this currency. */
    String amount(BigDecimal value) {
        String n = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US)).format(value.setScale(0, RoundingMode.HALF_UP));
        return switch (this) {
            case PEN -> "S/ " + n;
            case EUR -> "€" + n;
            case USD -> "US$ " + n;
        };
    }

    String name(boolean spanish) {
        return spanish ? this.spanish : english;
    }
}
