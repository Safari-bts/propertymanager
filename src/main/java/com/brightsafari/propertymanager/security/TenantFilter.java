package com.brightsafari.propertymanager.security;

import com.brightsafari.propertymanager.domain.Landlord;
import com.brightsafari.propertymanager.repository.LandlordRepository;
import com.brightsafari.propertymanager.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class TenantFilter extends OncePerRequestFilter {

    private final LandlordRepository landlordRepository;

    public TenantFilter(LandlordRepository landlordRepository) {
        this.landlordRepository = landlordRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        
        // If the user is logged in and authenticated (not anonymous)
        if (auth != null && auth.isAuthenticated() && !auth.getPrincipal().equals("anonymousUser")) {
            String email = auth.getName();
            Landlord landlord = landlordRepository.findByEmail(email).orElse(null);
            if (landlord != null) {
                // Set the ID in our ThreadLocal so Hibernate @TenantId works!
                TenantContext.setTenantId(landlord.getId());
            }
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            // Always clear the context after the request finishes
            TenantContext.clear();
        }
    }
}