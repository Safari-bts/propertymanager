package com.brightsafari.propertymanager.importer;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/** What Claude returns when it reads a landlord's file. Also the JSON schema its structured output must follow. */
public record ExtractedPortfolio(
        @JsonPropertyDescription("One entry per rentable space (room, frame, plot of land or whole house), in the order they appear.")
        List<Space> spaces,
        @JsonPropertyDescription("One or two short sentences for the landlord, in plain English: anything unclear, "
                + "skipped or assumed. Empty string if everything was clear.")
        String note) {

    public record Space(
            @JsonPropertyDescription("Name of the building or property, exactly as written.")
            String property,
            @JsonPropertyDescription("APARTMENT (let by the room), COMMERCIAL (shop frames, offices), HOUSE (one whole "
                    + "house let as one), MIXED (both rooms and frames) or LAND (land rented by the plot: kiwanja, shamba, "
                    + "parking yard). Empty string if it cannot be told.")
            String propertyType,
            @JsonPropertyDescription("Street or area, if given; otherwise empty string.")
            String address,
            @JsonPropertyDescription("City or town, if given; otherwise empty string.")
            String city,
            @JsonPropertyDescription("Room, frame or plot number/label, e.g. A1, F3 or Plot 2. Empty string for a whole house.")
            String space,
            @JsonPropertyDescription("SINGLE, SELF_CONTAINED, ROOM_SITTING (room with sitting room), FLAT, or FRAME "
                    + "(a shop/business frame), or PLOT (a plot of land). Empty string if not stated.")
            String spaceType,
            @JsonPropertyDescription("Rent for ONE month in TZS as plain digits, e.g. 150000. If only a rent for "
                    + "several months is given, divide it to one month. Empty string if not given.")
            String monthlyRent,
            @JsonPropertyDescription("Tenant's full name, or empty string if the space is vacant or unnamed.")
            String tenant,
            @JsonPropertyDescription("Tenant's phone number exactly as written, or empty string.")
            String phone,
            @JsonPropertyDescription("Tenant's email, or empty string.")
            String email,
            @JsonPropertyDescription("sw or en if the document says which language the tenant prefers; otherwise empty string.")
            String language,
            @JsonPropertyDescription("Date the tenant moved in or the lease started, as YYYY-MM-DD. Dates in Tanzania "
                    + "are written day first (5/12/2026 is 5 December 2026). Empty string if not given.")
            String startDate,
            @JsonPropertyDescription("How many months the tenant pays at a time: 1, 3, 6 or 12, as stated or clearly "
                    + "shown by their payments. Empty string if unclear.")
            String cycleMonths,
            @JsonPropertyDescription("Last day already paid for, as YYYY-MM-DD, if the document states it "
                    + "(e.g. \"paid until\", \"amelipa hadi\"). Empty string otherwise.")
            String paidUntil,
            @JsonPropertyDescription("Total rent paid since the start date, in TZS as plain digits: the sum of all "
                    + "rent payments listed for this tenant and space. Empty string if none are listed.")
            String amountPaid,
            @JsonPropertyDescription("Date of the most recent payment as YYYY-MM-DD, or empty string.")
            String lastPaidOn,
            @JsonPropertyDescription("How the most recent payment was made: MPESA, TIGOPESA (also Mixx by Yas), "
                    + "AIRTEL, HALOPESA, BANK or CASH. Empty string if not stated.")
            String paymentMethod,
            @JsonPropertyDescription("Receipt or transaction reference of the most recent payment, or empty string.")
            String reference) {

        ImportRow toRow() {
            ImportRow r = new ImportRow();
            r.setProperty(Values.clean(property));
            r.setPropertyType(Values.clean(propertyType));
            r.setAddress(Values.clean(address));
            r.setCity(Values.clean(city));
            r.setSpace(Values.clean(space));
            r.setSpaceType(Values.clean(spaceType));
            r.setRent(Values.clean(monthlyRent));
            r.setTenant(Values.clean(tenant));
            r.setPhone(Values.clean(phone));
            r.setEmail(Values.clean(email));
            r.setLanguage(Values.clean(language));
            r.setStartDate(Values.clean(startDate));
            r.setCycle(Values.clean(cycleMonths));
            r.setPaidUntil(Values.clean(paidUntil));
            r.setAmountPaid(Values.clean(amountPaid));
            r.setLastPaidOn(Values.clean(lastPaidOn));
            r.setMethod(Values.clean(paymentMethod));
            r.setReference(Values.clean(reference));
            return TemplateParser.tidy(r);
        }
    }
}
