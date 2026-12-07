package com.brightsafari.propertymanager.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Used when no Resend key is configured (local development): the email is written to the log instead of being
 * sent, so sign-up codes can still be read from the console.
 */
public class LogMailer implements Mailer {

    private static final Logger log = LoggerFactory.getLogger(LogMailer.class);

    @Override
    public void send(Mail mail) {
        log.info("EMAIL NOT SENT (no RESEND_API_KEY). To: {} | Subject: {}\n{}", mail.to(), mail.subject(), mail.text());
    }

    @Override
    public boolean isLive() { return false; }
}
