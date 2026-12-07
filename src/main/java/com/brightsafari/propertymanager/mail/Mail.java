package com.brightsafari.propertymanager.mail;

/**
 * One outgoing email. {@code fromName} is the display name shown to the recipient; the address is always
 * the app's own no-reply address. {@code replyTo} may be null.
 */
public record Mail(String fromName, String to, String replyTo, String subject, String text, String html) {
}
