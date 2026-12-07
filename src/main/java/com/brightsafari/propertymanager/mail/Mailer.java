package com.brightsafari.propertymanager.mail;

/** Sends email. Implementations: {@link ResendMailer} in production, {@link LogMailer} when no key is set. */
public interface Mailer {

    /** @throws MailFailedException when the email could not be handed to the provider */
    void send(Mail mail);

    /** False when emails only go to the log (local development without a key). */
    boolean isLive();
}
