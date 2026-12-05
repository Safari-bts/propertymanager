package com.brightsafari.propertymanager.web.form;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.Data;

import com.brightsafari.propertymanager.domain.Tenant;

@Data
public class TenantForm {

    @NotBlank(message = "{v.required}")
    @Size(max = 120, message = "{v.tooLong}")
    private String fullName;

    @NotBlank(message = "{v.required}")
    @Pattern(regexp = "^\\+?[0-9 ]{9,16}$", message = "{v.phone}")
    private String phone;

    @Email(message = "{v.email}")
    @Size(max = 150, message = "{v.tooLong}")
    private String email;

    @Pattern(regexp = "en|sw", message = "{v.required}")
    private String preferredLocale = "sw";

    @Size(max = 500, message = "{v.tooLong}")
    private String notes;

    public static TenantForm of(Tenant t) {
        TenantForm f = new TenantForm();
        f.setFullName(t.getFullName());
        f.setPhone(t.getPhone());
        f.setEmail(t.getEmail());
        f.setPreferredLocale(t.getPreferredLocale());
        f.setNotes(t.getNotes());
        return f;
    }
}
