package com.brightsafari.propertymanager.bills;

/** What a landlord's bill is for. */
public enum BillKind {
    /** Pango la ardhi: the yearly land rent paid to the government. */
    LAND_RENT,
    PROPERTY_TAX,
    /** Rent the landlord pays to someone else, e.g. for land they build on. */
    LEASE,
    INSURANCE,
    LOAN,
    UTILITIES,
    OTHER
}
