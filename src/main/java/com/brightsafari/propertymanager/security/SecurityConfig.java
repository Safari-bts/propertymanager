package com.brightsafari.propertymanager.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final TenantFilter tenantFilter;

    public SecurityConfig(TenantFilter tenantFilter) {
        this.tenantFilter = tenantFilter;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            // 1. Disable CSRF only for our temporary test API (we'll protect forms later)
            .csrf(csrf -> csrf.ignoringRequestMatchers("/api/test/**"))
            
            // 2. Define URL permissions
            .authorizeHttpRequests(auth -> auth
                // Public pages (Landing, Login, Language, Static assets)
                .requestMatchers("/", "/login", "/language", "/css/**", "/js/**", "/images/**", "/error").permitAll()
                // Everything else requires login
                .anyRequest().authenticated()
            )
            
            // 3. Configure Custom Login
            .formLogin(form -> form
                .loginPage("/login")
                .defaultSuccessUrl("/dashboard", true) // We will build this dashboard next!
                .permitAll()
            )
            
            // 4. Configure Logout
            .logout(logout -> logout
                .logoutSuccessUrl("/")
                .permitAll()
            )
            
            // 5. Add our custom TenantFilter before Spring's default auth filter
            .addFilterAfter(tenantFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}