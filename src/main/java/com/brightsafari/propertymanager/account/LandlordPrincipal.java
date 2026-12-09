package com.brightsafari.propertymanager.account;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.brightsafari.propertymanager.domain.Landlord;

/**
 * The signed-in landlord, as stored in the security context. Carries the id used to scope all data.
 * Until the email is verified the only role is UNVERIFIED, which reaches nothing but the code page.
 * An admin (named in ADMIN_EMAILS) is a verified landlord with the extra ADMIN role for the admin centre.
 * A suspended account is locked, so sign-in is refused.
 * {@code stamp} is the account's session stamp at sign-in: when it changes (new password, "sign out everywhere"),
 * this session is ended on its next click.
 * {@code secondStepDone}: an admin who signs in with their password must also enter a code emailed to them (two-step
 * sign-in). Until then their only role is SECOND_STEP, which reaches nothing but the code page.
 */
public record LandlordPrincipal(Long id, String email, String fullName, String passwordHash, boolean verified,
                                boolean admin, boolean suspended, int stamp, boolean secondStepDone)
        implements UserDetails {

    public static final String ROLE_LANDLORD = "ROLE_LANDLORD";
    public static final String ROLE_UNVERIFIED = "ROLE_UNVERIFIED";
    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_SECOND_STEP = "ROLE_SECOND_STEP";

    /** A landlord who is not an admin. */
    public static LandlordPrincipal of(Landlord l) {
        return of(l, false);
    }

    /** A fully signed-in landlord (any second step already done). */
    public static LandlordPrincipal of(Landlord l, boolean admin) {
        return new LandlordPrincipal(l.getId(), l.getEmail(), l.getFullName(), l.getPasswordHash(),
                l.isEmailVerified(), admin, l.isSuspended(), l.getSessionStamp(), true);
    }

    /** Right after the password was checked: an admin still has to enter the emailed code. */
    public static LandlordPrincipal afterPassword(Landlord l, boolean admin) {
        return new LandlordPrincipal(l.getId(), l.getEmail(), l.getFullName(), l.getPasswordHash(),
                l.isEmailVerified(), admin, l.isSuspended(), l.getSessionStamp(), !admin);
    }

    /** After the sign-up email code: entering it also counts as the second step. */
    public LandlordPrincipal asVerified() {
        return new LandlordPrincipal(id, email, fullName, null, true, admin, suspended, stamp, true);
    }

    /** After the emailed sign-in code was entered. */
    public LandlordPrincipal withSecondStep() {
        return new LandlordPrincipal(id, email, fullName, null, verified, admin, suspended, stamp, true);
    }

    /** True while an admin has entered the password but not yet the emailed code. */
    public boolean needsSecondStep() {
        return verified && !secondStepDone;
    }

    /** The same identity after the account's session stamp changed (so this session stays signed in). */
    public LandlordPrincipal withStamp(int newStamp) {
        return new LandlordPrincipal(id, email, fullName, null, verified, admin, suspended, newStamp, secondStepDone);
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
        if (!verified) {
            return List.of(new SimpleGrantedAuthority(ROLE_UNVERIFIED));
        }
        if (!secondStepDone) {
            return List.of(new SimpleGrantedAuthority(ROLE_SECOND_STEP));
        }
        return admin ? List.of(new SimpleGrantedAuthority(ROLE_LANDLORD), new SimpleGrantedAuthority(ROLE_ADMIN))
                : List.of(new SimpleGrantedAuthority(ROLE_LANDLORD));
    }

    @Override
    public boolean isAccountNonLocked() { return !suspended; }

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
