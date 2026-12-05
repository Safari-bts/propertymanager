package com.brightsafari.propertymanager.account;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.brightsafari.propertymanager.domain.Landlord;

/** The signed-in landlord, as stored in the security context. Carries the id used to scope all data. */
public record LandlordPrincipal(Long id, String email, String fullName, String passwordHash) implements UserDetails {

    public static LandlordPrincipal of(Landlord l) {
        return new LandlordPrincipal(l.getId(), l.getEmail(), l.getFullName(), l.getPasswordHash());
    }

    public String firstName() {
        return fullName.trim().split("\\s+")[0];
    }

    public String initials() {
        String[] parts = fullName.trim().split("\\s+");
        String last = parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : "";
        return (parts[0].substring(0, 1) + last).toUpperCase();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_LANDLORD"));
    }

    @Override
    public String getPassword() { return passwordHash; }

    @Override
    public String getUsername() { return email; }

    /** Never print the hash in logs. */
    @Override
    public String toString() {
        return "LandlordPrincipal[id=" + id + ", email=" + email + "]";
    }
}
