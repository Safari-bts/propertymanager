package com.brightsafari.propertymanager.ai;

/** Writes a reminder in English and Kiswahili from the facts given. */
public interface ReminderWriter {

    /**
     * @throws DraftUnavailableException when no draft could be produced (no credentials, API error, refusal)
     */
    DraftedReminder write(ReminderFacts facts);
}
