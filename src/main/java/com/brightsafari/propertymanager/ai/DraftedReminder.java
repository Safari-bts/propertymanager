package com.brightsafari.propertymanager.ai;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/** The two versions of one message. Also the JSON schema Claude's structured output must follow. */
public record DraftedReminder(
        @JsonPropertyDescription("The message in natural Tanzanian Kiswahili, ready to send by SMS or WhatsApp.")
        String kiswahili,
        @JsonPropertyDescription("The same message in plain English, ready to send by SMS or WhatsApp.")
        String english) {
}
