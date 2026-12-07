package com.brightsafari.propertymanager.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import com.brightsafari.propertymanager.config.ClockConfig;

/**
 * Formatting helpers for templates, used as {@code ${@fmt.money(x)}}.
 * Money is always grouped with commas (as on Tanzanian receipts); dates follow the page language.
 */
@Component("fmt")
public class Fmt {

    private static final DecimalFormatSymbols SYMBOLS = DecimalFormatSymbols.getInstance(Locale.ENGLISH);

    /** 1200000 → "TZS 1,200,000"; null → "—". */
    public String money(BigDecimal amount) {
        if (amount == null) {
            return "—";
        }
        return "TZS " + number(amount);
    }

    /** 1200000 → "1,200,000" (no decimals unless there are cents). */
    public String number(BigDecimal amount) {
        if (amount == null) {
            return "—";
        }
        DecimalFormat f = new DecimalFormat(amount.stripTrailingZeros().scale() > 0 ? "#,##0.00" : "#,##0", SYMBOLS);
        f.setRoundingMode(RoundingMode.HALF_UP);
        return f.format(amount);
    }

    /** "5 Dec 2026" / "5 Des 2026". */
    public String date(LocalDate d) {
        if (d == null) {
            return "—";
        }
        return d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocaleContextHolder.getLocale()));
    }

    /** A moment shown as its day in East Africa Time, e.g. when a reminder was sent. */
    public String date(Instant at) {
        return at == null ? "—" : date(LocalDate.ofInstant(at, ClockConfig.EAT));
    }

    /** Plain number for form defaults: 1200000.00 → "1200000". */
    public String plain(BigDecimal amount) {
        return amount == null ? "" : amount.stripTrailingZeros().toPlainString();
    }
}
