package com.brightsafari.propertymanager.digest;

import java.util.List;

import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.mail.Emails;
import com.brightsafari.propertymanager.mail.Emails.Section;
import com.brightsafari.propertymanager.mail.Mail;

/** Turns the morning's items into an email in the landlord's language. */
final class DigestEmail {

    /** Longer lists are cut; the rest is in the app. */
    static final int PER_SECTION = 12;

    private DigestEmail() {}

    static Mail of(Landlord to, List<DigestItem> items, Emails emails) {
        boolean sw = "sw".equals(to.getPreferredLocale());
        List<Section> sections = java.util.Arrays.stream(DigestItem.Section.values())
                .map(s -> section(s, items.stream().filter(i -> i.section() == s).map(DigestItem::text).toList(), sw))
                .filter(s -> !s.lines().isEmpty()).toList();
        return emails.morning(to, items.size(), sections);
    }

    private static Section section(DigestItem.Section s, List<String> lines, boolean sw) {
        int more = lines.size() - PER_SECTION;
        if (more > 0) {
            lines = new java.util.ArrayList<>(lines.subList(0, PER_SECTION));
            lines.add(sw ? "na nyingine " + more + " kwenye programu" : "and " + more + " more in the app");
        }
        return new Section(s.title(sw), lines);
    }
}
