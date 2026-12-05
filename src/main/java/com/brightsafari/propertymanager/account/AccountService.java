package com.brightsafari.propertymanager.account;

import java.util.Locale;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.repository.LandlordRepository;
import com.brightsafari.propertymanager.web.form.SignupForm;

/** Creates landlord accounts. */
@Service
public class AccountService {

    private final LandlordRepository landlords;
    private final PasswordEncoder passwordEncoder;

    public AccountService(LandlordRepository landlords, PasswordEncoder passwordEncoder) {
        this.landlords = landlords;
        this.passwordEncoder = passwordEncoder;
    }

    public static class EmailTakenException extends RuntimeException {
        public EmailTakenException() { super("Email already registered"); }
    }

    @Transactional
    public Landlord register(SignupForm form, Locale locale) {
        String email = form.getEmail().trim().toLowerCase(Locale.ROOT);
        if (landlords.existsByEmailIgnoreCase(email)) {
            throw new EmailTakenException();
        }
        String lang = "sw".equals(locale.getLanguage()) ? "sw" : "en";
        return landlords.save(new Landlord(email, passwordEncoder.encode(form.getPassword()),
                form.getFullName().trim(), blankToNull(form.getPhone()), lang));
    }

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
