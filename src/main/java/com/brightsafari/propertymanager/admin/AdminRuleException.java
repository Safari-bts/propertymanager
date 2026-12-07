package com.brightsafari.propertymanager.admin;

/** An admin action that isn't allowed (e.g. suspending yourself). {@code reasonKey} is a message key. */
public class AdminRuleException extends RuntimeException {

    private final String reasonKey;

    public AdminRuleException(String reasonKey) {
        super(reasonKey);
        this.reasonKey = reasonKey;
    }

    public String getReasonKey() { return reasonKey; }
}
