package com.brightsafari.propertymanager.account;

import java.util.function.Supplier;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.brightsafari.propertymanager.domain.Landlord;

/** Runs scheduled work as one landlord, so the usual separation between landlords' records applies to it too. */
@Component
public class ActingLandlord {

    public <T> T as(Landlord l, Supplier<T> work) {
        SecurityContext previous = SecurityContextHolder.getContext();
        try {
            LandlordPrincipal p = LandlordPrincipal.of(l);
            SecurityContext ctx = SecurityContextHolder.createEmptyContext();
            ctx.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p, null, p.getAuthorities()));
            SecurityContextHolder.setContext(ctx);
            return work.get();
        } finally {
            SecurityContextHolder.clearContext();
            if (previous.getAuthentication() != null) {
                SecurityContextHolder.setContext(previous);
            }
        }
    }
}
