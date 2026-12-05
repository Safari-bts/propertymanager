package com.brightsafari.propertymanager.web.form;

import java.math.BigDecimal;

/** Shows whole amounts without ".00" in form inputs (450000.00 → 450000), keeping real cents. */
public final class Amounts {

    private Amounts() {}

    public static BigDecimal forInput(BigDecimal amount) {
        if (amount == null) {
            return null;
        }
        BigDecimal stripped = amount.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }
}
