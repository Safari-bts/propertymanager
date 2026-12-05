package com.brightsafari.propertymanager.domain;

/** How rent reached the landlord. Mobile money dominates in Tanzania. */
public enum PaymentMethod {
    MPESA("M-Pesa"), TIGOPESA("Mixx by Yas (Tigo Pesa)"), AIRTEL("Airtel Money"), HALOPESA("HaloPesa"),
    BANK("Bank"), CASH("Cash");

    private final String label;

    PaymentMethod(String label) {
        this.label = label;
    }

    /** Brand names are the same in English and Kiswahili, except Bank and Cash (translated in templates). */
    public String label() {
        return label;
    }
}
