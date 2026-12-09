package com.brightsafari.propertymanager.web.form;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.Data;

@Data
public class SignupForm {

    @NotBlank(message = "{v.required}")
    @Size(max = 120, message = "{v.tooLong}")
    private String fullName;

    @NotBlank(message = "{v.required}")
    @Email(message = "{v.email}")
    @Size(max = 150, message = "{v.tooLong}")
    private String email;

    @Pattern(regexp = "^$|^\\+?[0-9 ]{9,16}$", message = "{v.phone}")
    private String phone;

    /** 72 is BCrypt's input limit. More rules in PasswordPolicy. */
    @Size(min = 10, max = 72, message = "{v.password}")
    private String password;

    @AssertTrue(message = "{v.acceptTerms}")
    private boolean acceptTerms;
}
