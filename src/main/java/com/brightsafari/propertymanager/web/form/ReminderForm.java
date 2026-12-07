package com.brightsafari.propertymanager.web.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.Data;

import com.brightsafari.propertymanager.domain.Reminder;

/** The landlord's edits to a draft: both texts and which language to send. */
@Data
public class ReminderForm {

    @NotBlank(message = "{v.required}")
    @Size(max = 1000, message = "{v.tooLong}")
    private String bodySw;

    @NotBlank(message = "{v.required}")
    @Size(max = 1000, message = "{v.tooLong}")
    private String bodyEn;

    @Pattern(regexp = "en|sw")
    private String locale = "sw";

    public static ReminderForm of(Reminder r) {
        ReminderForm f = new ReminderForm();
        f.setBodySw(r.getBodySw());
        f.setBodyEn(r.getBodyEn());
        f.setLocale(r.getLocale());
        return f;
    }
}
