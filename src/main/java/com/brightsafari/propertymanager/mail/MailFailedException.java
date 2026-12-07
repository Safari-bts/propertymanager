package com.brightsafari.propertymanager.mail;

/** The email was not sent. {@code reasonKey} is a message key to show the landlord. */
public class MailFailedException extends RuntimeException {

    private final String reasonKey;

    public MailFailedException(String reasonKey, String detail, Throwable cause) {
        super(detail, cause);
        this.reasonKey = reasonKey;
    }

    public String getReasonKey() { return reasonKey; }
}
