package com.brightsafari.propertymanager.account;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.brightsafari.propertymanager.repository.LandlordRepository;

/** Loads a landlord by email for Spring Security's form login. */
@Service
public class LandlordUserDetailsService implements UserDetailsService {

    private final LandlordRepository landlords;
    private final AdminAccess admins;

    public LandlordUserDetailsService(LandlordRepository landlords, AdminAccess admins) {
        this.landlords = landlords;
        this.admins = admins;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        return landlords.findByEmailIgnoreCase(email.trim())
                .map(l -> LandlordPrincipal.afterPassword(l, admins.isAdmin(l.getEmail())))
                .orElseThrow(() -> new UsernameNotFoundException("No account for that email"));
    }
}
