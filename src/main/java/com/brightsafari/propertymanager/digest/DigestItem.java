package com.brightsafari.propertymanager.digest;

/**
 * One line of the morning email. {@code key} says what it is about; once a key has been emailed it isn't news again
 * (late ones get a new key every week, so they come back weekly until paid).
 */
record DigestItem(String key, Section section, String text) {

    /** In the order they appear in the email. */
    enum Section {
        OVERDUE("Rent overdue", "Kodi iliyochelewa"),
        RENT_DUE("Rent due soon", "Kodi inayokaribia"),
        BILLS("Bills you need to pay", "Bili unazopaswa kulipa"),
        LEASES("Leases ending", "Mikataba inayoisha");

        private final String en;
        private final String sw;

        Section(String en, String sw) {
            this.en = en;
            this.sw = sw;
        }

        String title(boolean swahili) { return swahili ? sw : en; }
    }
}
