package com.brightsafari.propertymanager.importer;

import java.io.Serializable;

import lombok.Data;

/**
 * One line of an import: a rentable space, and optionally who rents it and what they have paid.
 * Everything is text, exactly as read from the file or typed on the review screen, so nothing is lost
 * to a conversion error; {@link ImportChecker} reads and checks the values.
 *
 * <p>A whole house is one row with no space label. A tenant renting two frames is two rows with the same phone.
 */
@Data
public class ImportRow implements Serializable {

    /** Unticked rows are skipped. */
    private boolean include = true;

    // ----- the property -----
    private String property = "";
    /** Apartment (rooms), commercial (frames), house (whole), mixed or land (plots). */
    private String propertyType = "";
    private String address = "";
    private String city = "";

    // ----- the space -----
    /** Room or frame number, e.g. "A1" or "F3". Blank for a whole house. */
    private String space = "";
    /** Single, self-contained, room & sitting room, flat, or frame. */
    private String spaceType = "";
    /** Monthly rent, TZS. */
    private String rent = "";

    // ----- the tenant (all blank = a vacant space) -----
    private String tenant = "";
    private String phone = "";
    private String email = "";
    /** sw or en: the language reminders are written in. */
    private String language = "";

    // ----- the lease and what has been paid -----
    private String startDate = "";
    /** Months paid at a time: 1, 3, 6 or 12. */
    private String cycle = "";
    /** True when the file did not say and the review screen filled in "monthly"; shown as a note. */
    private boolean cycleAssumed;
    /** The day the paid period ends (use this or amountPaid). */
    private String paidUntil = "";
    /** Total rent paid since the start (use this or paidUntil). */
    private String amountPaid = "";
    private String lastPaidOn = "";
    private String method = "";
    private String reference = "";

    public boolean hasTenant() {
        return !Values.blank(tenant) || !Values.blank(phone);
    }

    public boolean isEmpty() {
        return Values.blank(property) && Values.blank(space) && Values.blank(tenant) && Values.blank(phone)
                && Values.blank(rent);
    }
}
