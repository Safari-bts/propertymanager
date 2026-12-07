package com.brightsafari.propertymanager.account;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Who may open the admin centre: the accounts whose emails are listed in {@code ADMIN_EMAILS}
 * (comma-separated). Kept out of the code and the database, so the public repo names nobody and
 * a database leak can't grant admin rights.
 */
@Component
public class AdminAccess {

    private final Set<String> emails;

    public AdminAccess(@Value("${app.admin.emails:}") String list) {
        this.emails = Arrays.stream(list.split(","))
                .map(e -> e.strip().toLowerCase(Locale.ROOT))
                .filter(e -> !e.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    public boolean isAdmin(String email) {
        return email != null && emails.contains(email.strip().toLowerCase(Locale.ROOT));
    }

    public int count() {
        return emails.size();
    }
}
