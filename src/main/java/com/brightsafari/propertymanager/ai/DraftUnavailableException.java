package com.brightsafari.propertymanager.ai;

/** Claude could not write the draft. {@code reasonKey} is a message key the page can show the landlord. */
public class DraftUnavailableException extends RuntimeException {

    private final String reasonKey;

    public DraftUnavailableException(String reasonKey, String detail, Throwable cause) {
        super(detail, cause);
        this.reasonKey = reasonKey;
    }

    public String getReasonKey() { return reasonKey; }
}
